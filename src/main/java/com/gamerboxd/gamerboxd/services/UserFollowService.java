package com.gamerboxd.gamerboxd.services;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserFollow;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@Service
public class UserFollowService {
    private final UserRepository userRepository;
    private final UserFollowRepository userFollowRepository;
    private final NotificationService notificationService;

    public UserFollowService(UserRepository userRepository, UserFollowRepository userFollowRepository,
            NotificationService notificationService) {
        this.userRepository = userRepository;
        this.userFollowRepository = userFollowRepository;
        this.notificationService = notificationService;
    }

    public boolean toggleFollow(int followingUserId, int followedUserId) {
        if (followingUserId == followedUserId) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't follow yourself.");
        }

        User followedUser = userRepository.findById(followedUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));

        if (followedUser.isPrivateAccount()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can't follow a private user.");
        }

        Optional<UserFollow> existing = userFollowRepository.findByFollowedUserIdAndFollowingUserId(followedUserId,
                followingUserId);
        if (existing.isPresent()) {
            userFollowRepository.delete(existing.get());
            return false;
        }

        User followingUser = userRepository.findById(followingUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));

        notificationService.pushNotification("New Follower",
                String.format("%s started following you.", followingUser.getUsername()), followedUser);

        userFollowRepository.save(new UserFollow(userRepository.getReferenceById(followingUserId), followedUser));
        return true;
    }

    public long getFollowingCount(int followingUserId) {
        return userFollowRepository.countByFollowingUserId(followingUserId);
    }

    public long getFollowCount(int followedUserId) {
        return userFollowRepository.countByFollowedUserId(followedUserId);
    }

    public boolean isFollowing(int followingUserId, int followedUserId) {
        return userFollowRepository.existsByFollowedUserIdAndFollowingUserId(followedUserId, followingUserId);
    }

    public List<User> getFollowers(int userId, boolean includePrivate) {
        return userFollowRepository.findByFollowedUserIdOrderByCreatedAtDesc(userId).stream()
                .map(UserFollow::getFollowingUser)
                .filter(u -> includePrivate || !u.isPrivateAccount())
                .toList();
    }

    public List<User> getFollowing(int userId) {
        return userFollowRepository.findByFollowingUserIdOrderByCreatedAtDesc(userId).stream()
                .map(UserFollow::getFollowedUser)
                .toList();
    }
}
