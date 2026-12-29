package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.*;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.PaymentMethod;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.ForbiddenException;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.services.RiderService;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategySelector;
import com.saurabh.ridebooking.utils.GeometryUtils;
import com.saurabh.ridebooking.utils.MoneyUtils;
import com.saurabh.ridebooking.utils.PaginationUtils;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderServiceImpl implements RiderService {

    private final RiderRepository riderRepository;
    private final UserRepository userRepository;
    private final RideRequestRepository rideRequestRepository;
    private final ModelMapper modelMapper;
    private final RideFareCalculationStrategySelector fareCalculationStrategySelector;
    private final GeometryFactory geometryFactory;
    private final RideService rideService;
    private final RatingService ratingService;
    private final PaymentService paymentService;
    private final RideMapper rideMapper;
    private final RideUpdatePublisher rideUpdatePublisher;

    public RiderServiceImpl(
            RiderRepository riderRepository,
            UserRepository userRepository,
            RideRequestRepository rideRequestRepository,
            ModelMapper modelMapper,
            RideFareCalculationStrategySelector fareCalculationStrategySelector,
            GeometryFactory geometryFactory,
            RideService rideService,
            RatingService ratingService,
            PaymentService paymentService,
            RideMapper rideMapper,
            RideUpdatePublisher rideUpdatePublisher
    ) {
        this.riderRepository = riderRepository;
        this.userRepository = userRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.modelMapper = modelMapper;
        this.fareCalculationStrategySelector = fareCalculationStrategySelector;
        this.geometryFactory = geometryFactory;
        this.rideService = rideService;
        this.ratingService = ratingService;
        this.paymentService = paymentService;
        this.rideMapper = rideMapper;
        this.rideUpdatePublisher = rideUpdatePublisher;
    }

    // Not transactional, so no database connection is held while the routing
    // server answers.
    @Override
    public FareEstimateDto estimateFare(
            FareEstimateRequestDto fareEstimateRequestDto
    ) {

        RideRequestDto route = new RideRequestDto();
        route.setPickupLocation(fareEstimateRequestDto.getPickupLocation());
        route.setDropLocation(fareEstimateRequestDto.getDropLocation());

        return new FareEstimateDto(calculateFare(route));
    }

    @Override
    @Transactional
    public RideRequestDto requestRide(
            RideRequestDto rideRequestDto
    ) {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        String email = authentication.getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found"
                        )
                );

        Rider rider = riderRepository.findByUser(user)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Rider profile not found"
                        )
                );

        // Copy only the fields a rider may choose. Mapping the whole DTO would
        // let a client-supplied id overwrite another rider's request.
        RideRequest rideRequest = new RideRequest();

        rideRequest.setPaymentMethod(
                rideRequestDto.getPaymentMethod()
        );

        rideRequest.setPickupLocation(
                GeometryUtils.toPoint(
                        rideRequestDto.getPickupLocation(),
                        geometryFactory
                )
        );

        rideRequest.setDropOffLocation(
                GeometryUtils.toPoint(
                        rideRequestDto.getDropLocation(),
                        geometryFactory
                )
        );

        rideRequest.setRider(rider);

        rideRequest.setRideRequestStatus(
                RideRequestStatus.PENDING
        );

        double fare = calculateFare(rideRequestDto);

        if (rideRequest.getPaymentMethod() == PaymentMethod.WALLET) {
            paymentService.ensureWalletCanPay(user, fare);
        }

        rideRequest.setFare(fare);

        RideRequest savedRideRequest =
                rideRequestRepository.save(rideRequest);

        RideRequestDto response = rideMapper.toRideRequestDto(savedRideRequest);

        RideRequest assignedRideRequest =
                rideService.matchWithDrivers(response);

        if (assignedRideRequest != null) {

            response.setRideRequestStatus(
                    RideRequestStatus.ASSIGNED
            );

        } else {

            response.setRideRequestStatus(
                    RideRequestStatus.PENDING
            );
        }

        return response;
    }

    /** Used for estimates and requests alike, so that both give the same fare. */
    private double calculateFare(RideRequestDto rideRequestDto) {
        return MoneyUtils.round(
                fareCalculationStrategySelector
                        .getStrategy()
                        .calculateFare(rideRequestDto)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public RideRequestDto getMyRideRequest(Long rideRequestId) {

        Rider rider = getCurrentRider();

        RideRequest rideRequest = rideRequestRepository.findById(rideRequestId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Ride request not found"
                        )
                );

        checkOwner(rideRequest, rider);

        return rideMapper.toRideRequestDto(rideRequest);
    }

    @Override
    @Transactional
    public RideRequestDto cancelRideRequest(Long rideRequestId) {

        Rider rider = getCurrentRider();

        // Lock the request so a driver cannot accept it while it is cancelled.
        RideRequest rideRequest = rideRequestRepository.findByIdForUpdate(rideRequestId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Ride request not found"
                        )
                );

        checkOwner(rideRequest, rider);

        boolean wasOffered =
                rideRequest.getRideRequestStatus() == RideRequestStatus.ASSIGNED;

        switch (rideRequest.getRideRequestStatus()) {
            case PENDING, ASSIGNED ->
                    rideRequest.setRideRequestStatus(RideRequestStatus.CANCELLED);
            case CONFIRMED -> throw new IllegalStateException(
                    "A driver has already accepted this request. Cancel the ride instead"
            );
            case CANCELLED -> throw new IllegalStateException(
                    "Ride request is already cancelled"
            );
            case EXPIRED -> throw new IllegalStateException(
                    "Ride request has already expired"
            );
        }

        RideRequest cancelledRequest = rideRequestRepository.save(rideRequest);

        rideUpdatePublisher.requestChanged(cancelledRequest);
        if (wasOffered && cancelledRequest.getDriver() != null) {
            rideUpdatePublisher.offerWithdrawn(
                    cancelledRequest,
                    cancelledRequest.getDriver()
            );
        }

        return rideMapper.toRideRequestDto(cancelledRequest);
    }

    private void checkOwner(RideRequest rideRequest, Rider rider) {

        if (rideRequest.getRider() == null
                || !rideRequest.getRider().getId().equals(rider.getId())) {

            throw new ForbiddenException(
                    "Ride request does not belong to this rider"
            );
        }
    }

    @Override
    @Transactional
    public RiderRideDto cancelRide(Long rideId) {

        Rider rider = getCurrentRider();

        Ride ride = rideService.getRideByIdForUpdate(rideId);

        if (ride.getRider() == null
                || !ride.getRider().getId().equals(rider.getId())) {

            throw new ForbiddenException(
                    "Ride is not assigned to this rider"
            );
        }

        Ride updatedRide =
                rideService.updateRideStatus(
                        ride,
                        RideStatus.CANCELLED
                );

        if (updatedRide.getDriver() != null) {
            updatedRide.getDriver().setAvailable(true);
        }

        return rideMapper.toRiderRideDto(updatedRide);
    }

    @Override
    public DriverDto rateDriver(
            Long rideId,
            Integer rating
    ) {

        Rider rider = getCurrentRider();

        Driver driver =
                ratingService.rateDriver(
                        rideId,
                        rider.getUser(),
                        rating
                );

        return modelMapper.map(
                driver,
                DriverDto.class
        );
    }

    @Override
    @Transactional(readOnly = true)
    public RiderDto getMyProfile() {

        Rider rider = getCurrentRider();

        return modelMapper.map(
                rider,
                RiderDto.class
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDto<RiderRideDto> getAllMyRides(
            int page,
            int size
    ) {

        Rider rider = getCurrentRider();

        return PageResponseDto.from(
                rideService.getAllRidesOfRider(
                        rider,
                        PaginationUtils.createPageRequest(page, size)
                ).map(rideMapper::toRiderRideDto)
        );
    }

    private Rider getCurrentRider() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        String email = authentication.getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found"
                        )
                );

        return riderRepository.findByUser(user)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Rider profile not found"
                        )
                );
    }
}
