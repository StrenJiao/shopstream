package hu.unimiskolc.dwa.shopstream.common.events;

/** Lifecycle states carried by {@link OrderEvent}. */
public enum OrderEventType {
    PLACED,
    CONFIRMED,
    REJECTED
}
