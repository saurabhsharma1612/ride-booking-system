package com.saurabh.ridebooking.services;

import org.locationtech.jts.geom.Point;

public interface DistanceService {

    /**
     * Returns the driving distance between two points, in kilometres.
     */
    double calculateDistance(Point src, Point dest);
}
