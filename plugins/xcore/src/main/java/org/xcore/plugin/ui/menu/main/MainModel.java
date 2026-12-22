package org.xcore.plugin.ui.menu.main;

import java.util.List;

/**
 * What the main menu shows.
 *
 * @param server       the name of this server
 * @param online       how many players are on it
 * @param destinations the places this server has
 * @param unread       private messages not read yet; 0 until storage answers
 * @param requests     friend requests not answered yet; 0 until storage answers
 * @param links        the project's pages, those that have an address
 */
record MainModel(Page page, String server, int online, List<Destination> destinations,
                 int unread, int requests, String version, List<Link> links) {

    enum Page {MENU, ABOUT}

    /**
     * A page outside the game.
     *
     * @param key       names it in the bundle
     * @param community whether players meet there; the project is made on the others
     */
    record Link(char glyph, String key, String url, boolean community) {}

    MainModel {
        destinations = List.copyOf(destinations);
        links = List.copyOf(links);
    }

    MainModel on(Page page) {
        return new MainModel(page, server, online, destinations, unread, requests, version, links);
    }

    MainModel withNews(int unread, int requests) {
        return new MainModel(page, server, online, destinations, unread, requests, version, links);
    }

    /** What waits for the player behind {@code destination}. */
    int news(Destination destination) {
        return switch (destination) {
            case MESSAGES -> unread;
            case FRIENDS -> requests;
            default -> 0;
        };
    }
}
