package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.configs.LiveUpdateProperties;
import com.saurabh.ridebooking.services.LiveUpdate.Channel;
import com.saurabh.ridebooking.services.LoginSessionService.SessionEnded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The open live update connections of this app instance. Each connection has
 * its own queue and thread, so a slow phone never delays a ride or other users.
 */
@Component
public class LiveUpdateConnections {

    private static final Logger log =
            LoggerFactory.getLogger(LiveUpdateConnections.class);

    static final int MAX_PER_CHANNEL = 5;
    static final int MAX_WAITING_UPDATES = 100;

    private final Map<Channel, List<Connection>> connections =
            new ConcurrentHashMap<>();
    private final LiveUpdateProperties properties;

    private volatile boolean shuttingDown;

    public LiveUpdateConnections(LiveUpdateProperties properties) {
        this.properties = properties;
    }

    /**
     * Opens a connection whose first update is the current state. Changes made
     * while the state is being read are kept and sent after it, so none is lost.
     */
    public SseEmitter open(
            Channel channel, UUID sessionId, Supplier<?> currentState
    ) {

        SseEmitter emitter =
                new SseEmitter(properties.maxConnectionTime().toMillis());
        Connection connection = new Connection(channel, sessionId, emitter);

        emitter.onTimeout(emitter::complete);
        emitter.onCompletion(connection::closedByServer);
        emitter.onError(error -> connection.closedByServer());

        add(connection);

        try {
            Object state = currentState.get();
            Thread.ofVirtual()
                    .name("live-updates")
                    .start(() -> connection.run(state));
        } catch (RuntimeException ex) {
            connection.close();
            throw ex;
        }

        return emitter;
    }

    /** Runs after the commit, so nobody hears of a change that is undone. */
    @TransactionalEventListener
    public void send(LiveUpdate update) {

        connections.getOrDefault(update.channel(), List.of())
                .forEach(connection -> connection.add(update));
    }

    /** Nothing more is sent to an app that has logged out. */
    @TransactionalEventListener
    public void closeFor(SessionEnded ended) {

        connections.values().forEach(open -> open.stream()
                .filter(connection -> connection.sessionId.equals(ended.sessionId()))
                .forEach(Connection::close));
    }

    /** Open connections would otherwise hold up a graceful shutdown. */
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {

        shuttingDown = true;
        connections.values().forEach(open -> open.forEach(Connection::close));
    }

    private void add(Connection connection) {

        List<Connection> replaced = new ArrayList<>();

        connections.compute(connection.channel, (channel, open) -> {
            List<Connection> updated =
                    open == null ? new ArrayList<>() : new ArrayList<>(open);
            updated.add(connection);
            while (updated.size() > MAX_PER_CHANNEL) {
                replaced.add(updated.removeFirst());
            }
            return List.copyOf(updated);
        });

        replaced.forEach(Connection::close);

        if (shuttingDown) {
            connection.close();
        }
    }

    private void remove(Connection connection) {

        connections.computeIfPresent(connection.channel, (channel, open) -> {
            List<Connection> updated = new ArrayList<>(open);
            updated.remove(connection);
            return updated.isEmpty() ? null : List.copyOf(updated);
        });
    }

    private final class Connection {

        private final Channel channel;
        private final UUID sessionId;
        private final SseEmitter emitter;
        private final BlockingQueue<LiveUpdate> waiting =
                new LinkedBlockingQueue<>(MAX_WAITING_UPDATES);

        private volatile boolean closed;
        private volatile boolean finished;

        private Connection(Channel channel, UUID sessionId, SseEmitter emitter) {
            this.channel = channel;
            this.sessionId = sessionId;
            this.emitter = emitter;
        }

        private void add(LiveUpdate update) {

            // Skipping an update would leave the app showing something wrong.
            // Closing makes it connect again and get the current state.
            if (!closed && !waiting.offer(update)) {
                close();
            }
        }

        private void close() {

            closed = true;
            remove(this);
            // Wakes the thread if it is waiting for an update.
            waiting.clear();
            waiting.offer(new LiveUpdate(channel, "closed", null));
        }

        /** The web server has already ended the response, so leave it alone. */
        private void closedByServer() {

            finished = true;
            close();
        }

        private void finish() {

            if (finished) {
                return;
            }

            try {
                emitter.complete();
            } catch (IllegalStateException ex) {
                // The web server ended the response at the same moment.
                log.debug("A live update connection had already ended", ex);
            }
        }

        private void run(Object state) {

            try {
                if (!closed) {
                    send("current-state", state);
                }

                while (!closed) {
                    LiveUpdate update = waiting.poll(
                            properties.heartbeatInterval().toMillis(),
                            TimeUnit.MILLISECONDS
                    );

                    if (closed) {
                        break;
                    }

                    if (update == null) {
                        emitter.send(SseEmitter.event().comment("keep-alive"));
                    } else {
                        send(update.name(), update.data());
                    }
                }
            } catch (IOException | IllegalStateException ex) {
                // The usual way to find out that the app has disconnected. The
                // web server notices too and ends the response itself.
                finished = true;
                log.debug("A live update connection was lost", ex);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException ex) {
                log.error("Could not send a live update", ex);
            } finally {
                close();
                finish();
            }
        }

        private void send(String name, Object data) throws IOException {

            emitter.send(
                    SseEmitter.event()
                            .name(name)
                            .data(data, MediaType.APPLICATION_JSON)
            );
        }
    }
}
