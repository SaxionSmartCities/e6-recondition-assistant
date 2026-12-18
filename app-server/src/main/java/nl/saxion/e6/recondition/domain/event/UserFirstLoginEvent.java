package nl.saxion.e6.recondition.domain.event;

import nl.saxion.e6.recondition.domain.entity.User;

/**
 * Event fired when a user logs in for the very first time and their local user entity is created.
 *
 * @param user the newly created local user entity
 */
public record UserFirstLoginEvent(User user) {}
