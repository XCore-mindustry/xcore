package org.xcore.scene.example;

/** A server the hub leads to, as {@code hub.json} lists them. */
public final class HubServer {
    public String id, name, host;
    public int port;
    /** Color of the planet's air and name. */
    public String color;

    /** For the JSON reader. */
    public HubServer() {}

    HubServer(String id, String name, int port, String color) {
        this.id = id;
        this.name = name;
        this.host = "127.0.0.1";
        this.port = port;
        this.color = color;
    }

    /** The network as {@code ServerRegistryService} knows it. */
    static HubServer[] defaults() {
        return new HubServer[]{
                new HubServer("mini-pvp", "Mini PvP", 7001, "ff6b5e"),
                new HubServer("hexedcore", "HexedCore", 7005, "c08bff"),
                new HubServer("mini-attack", "Mini Attack", 7003, "ffb074"),
                new HubServer("mini-surv", "Mini Survival", 7002, "7fc8ff"),
                new HubServer("sandbox", "Sandbox", 7010, "ff9ad8"),
                new HubServer("quadset", "Quadset", 7008, "5ee0e6"),
                new HubServer("rvsb", "Red vs Blue", 7006, "ff8fa8"),
                new HubServer("siege", "The Siege", 7007, "98d982"),
                new HubServer("tower-defence", "Tower Defence", 7009, "b98cff"),
                new HubServer("event", "Event", 7004, "c6f05a"),
                new HubServer("asthosus", "Asthosus", 7011, "b5c46a"),
        };
    }
}
