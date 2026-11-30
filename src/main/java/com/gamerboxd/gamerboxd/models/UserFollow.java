package com.gamerboxd.gamerboxd.models;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name="UserFollows",
    indexes = @Index(name = "idx_user_follows_followed", columnList = "followed_user_id"),
    uniqueConstraints = @UniqueConstraint(columnNames = {"following_user_id", "followed_user_id"}) // no duplicate user follows
)
public class UserFollow {
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(optional = false)
    private User followingUser;

    @ManyToOne(optional = false)
    private User followedUser;

    private LocalDateTime createdAt = LocalDateTime.now();

    public UserFollow() {}

    public UserFollow(User followingUser, User followedUser) {
        this.followingUser = followingUser;
        this.followedUser = followedUser;
    }

    public int getId() {
        return id;
    }

    public User getFollowingUser() {
        return followingUser;
    }

    public void setFollowingUser(User followingUser) {
        this.followingUser = followingUser;
    }

    public User getFollowedUser() {
        return followedUser;
    }

    public void setFollowedUser(User followedUser) {
        this.followedUser = followedUser;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
