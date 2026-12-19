package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The hops from the device that you address to the device that executes a request. Use a route to reach a device
 * that is not on the Ethernet network, for example a controller in a chassis, behind its communication module.
 *
 * <p>An empty route means that the addressed device executes the request. With a route, the client sends the
 * request inside an Unconnected_Send to the Connection Manager of the addressed device, which forwards it. A
 * connection carries the route in its path.
 * {@snippet class=JavadocSnippetsTest region=addresses}
 *
 * @param hops port segments, in the order of the hops, at most {@link #MAX_HOPS}; copied
 */
public record Route(List<CipPath.Port> hops) {

    /** Largest number of hops in a route. */
    public static final int MAX_HOPS = 8;

    private static final Route NONE = new Route(List.of());

    /**
     * Copies the hops.
     *
     * @throws IllegalArgumentException if there are more than {@link #MAX_HOPS} hops
     * @throws NullPointerException     if {@code hops} or one of its elements is {@code null}
     */
    public Route {
        hops = List.copyOf(hops);
        if (hops.size() > MAX_HOPS) {
            throw new IllegalArgumentException("too many hops");
        }
    }

    /**
     * Returns the empty route: the addressed device executes the request.
     *
     * @return the empty route
     */
    public static Route none() {
        return NONE;
    }

    /**
     * Returns the route through the backplane of a chassis to a slot: one hop out of port 1 to the slot number.
     * For example, {@code Route.backplane(0)} reaches a controller in slot 0, behind the communication module that
     * you address.
     *
     * @param slot slot number, 0 to 255
     * @return the route
     * @throws IllegalArgumentException if {@code slot} is not 0 to 255
     */
    public static Route backplane(int slot) {
        if (slot < 0 || slot > 255) {
            throw new IllegalArgumentException("slot out of range: " + slot);
        }
        return new Route(List.of(new CipPath.Port(1, CipData.of(new byte[] {(byte) slot}))));
    }

    /**
     * Returns whether the route has no hop.
     *
     * @return {@code true} if the addressed device executes the request
     */
    public boolean isEmpty() {
        return hops.isEmpty();
    }
}
