package gtnhqol.mobsinfo.neoforge;

import gtnhqol.mobsinfo.client.ClientState;

/** Keeps the client classes out of the registration code a dedicated server runs. */
final class ClientHandlers {

    private ClientHandlers() {}

    static void receive(byte[] bytes) {
        ClientState.receive(bytes);
    }
}
