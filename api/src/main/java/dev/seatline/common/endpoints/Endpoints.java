package dev.seatline.common.endpoints;

public final class Endpoints {
    private Endpoints() {}
    public static final String BASE_PATH = "/api";
    public static final String SHOWS = BASE_PATH + "/shows";
    public static final String SEATS = SHOWS + "/{id}/seats";
    public static final String HOLDS = BASE_PATH + "/holds";
    public static final String HOLD = HOLDS + "/{id}";
    public static final String TICKETS = HOLD + "/tickets";
    public static final String DEMO_CHECKOUT = HOLD + "/demo-checkout";
}
