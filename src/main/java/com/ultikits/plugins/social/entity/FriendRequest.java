package com.ultikits.plugins.social.entity;

import lombok.Data;
import lombok.AllArgsConstructor;

import java.util.UUID;

/**
 * Friend request entity.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Data
@AllArgsConstructor
public class FriendRequest {
    
    private UUID sender;
    private String senderName;
    private UUID receiver;
    private long timestamp;
    
    /**
     * Check if request has expired.
     * @deprecated Use {@link #isExpired(int, long)} with the current time from the caller's clock.
     */
    @Deprecated
    public boolean isExpired(int timeoutSeconds) {
        return isExpired(timeoutSeconds, System.currentTimeMillis());
    }

    public boolean isExpired(int timeoutSeconds, long now) {
        return now - timestamp > timeoutSeconds * 1000L;
    }
    
    /**
     * Create a new friend request.
     * @deprecated Use {@link #create(UUID, String, UUID, long)} with an explicit timestamp.
     */
    @Deprecated
    public static FriendRequest create(UUID sender, String senderName, UUID receiver) {
        return create(sender, senderName, receiver, System.currentTimeMillis());
    }

    public static FriendRequest create(UUID sender, String senderName, UUID receiver, long timestamp) {
        return new FriendRequest(sender, senderName, receiver, timestamp);
    }
}
