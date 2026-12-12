package com.ultikits.plugins.social.entity;

import com.ultikits.ultitools.abstracts.data.BaseDataEntity;
import com.ultikits.ultitools.annotations.Column;
import com.ultikits.ultitools.annotations.Table;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.ToString;
import lombok.Builder;

import java.util.UUID;

/**
 * Friendship data entity.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@Table("friendships")
public class FriendshipData extends BaseDataEntity<String> {
    
    @Column("player_uuid")
    private String playerUuid;
    
    @Column("friend_uuid")
    private String friendUuid;
    
    @Column("friend_name")
    private String friendName;
    
    @Column("created_time")
    private long createdTime;
    
    @Column("nickname")
    private String nickname;
    
    @Column("favorite")
    private boolean favorite;

    // Each server-thread edit sets one field immediately before the service writes it.
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    private transient Edit lastEdit;

    public record Edit(String column, Object value) {}

    @Builder
    public FriendshipData(String playerUuid, String friendUuid, String friendName, long createdTime,
                          String nickname, boolean favorite) {
        this.playerUuid = playerUuid;
        this.friendUuid = friendUuid;
        this.friendName = friendName;
        this.createdTime = createdTime;
        this.nickname = nickname;
        this.favorite = favorite;
    }

    public void setFavorite(boolean favorite) {
        this.favorite = favorite;
        lastEdit = new Edit("favorite", favorite);
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
        lastEdit = new Edit("nickname", nickname);
    }

    /**
     * Create a new friendship.
     * @deprecated Use {@link #create(UUID, UUID, String, long)} with an explicit timestamp.
     */
    @Deprecated
    public static FriendshipData create(UUID playerUuid, UUID friendUuid, String friendName) {
        return create(playerUuid, friendUuid, friendName, System.currentTimeMillis());
    }

    public static FriendshipData create(UUID playerUuid, UUID friendUuid, String friendName, long createdTime) {
        return FriendshipData.builder()
            .playerUuid(playerUuid.toString())
            .friendUuid(friendUuid.toString())
            .friendName(friendName)
            .createdTime(createdTime)
            .favorite(false)
            .build();
    }
}
