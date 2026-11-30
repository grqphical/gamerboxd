package com.gamerboxd.gamerboxd.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserFollow;
import com.gamerboxd.gamerboxd.models.UserPrivacy;
import com.gamerboxd.gamerboxd.models.UserRole;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserFollowServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private UserFollowRepository userFollowRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private UserFollowService userFollowService;

    private final User john = new User(1, "john", "john@gmail.com", "pw", UserRole.USER);
    private final User olivia = new User(2, "olivia", "olivia@gmail.com", "pw", UserRole.USER);
    private final User sam = new User(3, "sam", "sam@gmail.com", "pw", UserRole.USER);

    @Test
    void toggleFollow_notFollowing_createsFollowAndReturnsTrue() {
        when(userRepository.findById(2)).thenReturn(Optional.of(olivia));
        when(userFollowRepository.findByFollowedUserIdAndFollowingUserId(2, 1)).thenReturn(Optional.empty());
        when(userRepository.findById(1)).thenReturn(Optional.of(john));
        when(userRepository.getReferenceById(1)).thenReturn(john);

        assertTrue(userFollowService.toggleFollow(1, 2));

        ArgumentCaptor<UserFollow> captor = ArgumentCaptor.forClass(UserFollow.class);
        verify(userFollowRepository).save(captor.capture());
        assertSame(john, captor.getValue().getFollowingUser());
        assertSame(olivia, captor.getValue().getFollowedUser());
    }

    @Test
    void toggleFollow_alreadyFollowing_removesFollowAndReturnsFalse() {
        UserFollow existing = new UserFollow(john, olivia);
        when(userRepository.findById(2)).thenReturn(Optional.of(olivia));
        when(userFollowRepository.findByFollowedUserIdAndFollowingUserId(2, 1)).thenReturn(Optional.of(existing));

        assertFalse(userFollowService.toggleFollow(1, 2));

        verify(userFollowRepository).delete(existing);
        verify(userFollowRepository, never()).save(any());
    }

    @Test
    void toggleFollow_self_throwsBadRequestWithoutTouchingDatabase() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userFollowService.toggleFollow(1, 1));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(userRepository, userFollowRepository);
    }

    @Test
    void toggleFollow_missingUser_throwsNotFound() {
        when(userRepository.findById(99)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userFollowService.toggleFollow(1, 99));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(userFollowRepository, never()).save(any());
    }

    @Test
    void toggleFollow_privateUser_throwsForbidden() {
        sam.setPrivacy(UserPrivacy.PRIVATE);
        when(userRepository.findById(3)).thenReturn(Optional.of(sam));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userFollowService.toggleFollow(1, 3));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(userFollowRepository, never()).save(any());
    }

    @Test
    void getFollowCount_returnsRepositoryCount() {
        when(userFollowRepository.countByFollowedUserId(2)).thenReturn(5L);

        assertEquals(5L, userFollowService.getFollowCount(2));
    }

    @Test
    void getFollowingCount_returnsRepositoryCount() {
        when(userFollowRepository.countByFollowingUserId(1)).thenReturn(4L);

        assertEquals(4L, userFollowService.getFollowingCount(1));
    }

    @Test
    void isFollowing_returnsRepositoryAnswer() {
        when(userFollowRepository.existsByFollowedUserIdAndFollowingUserId(2, 1)).thenReturn(true);
        when(userFollowRepository.existsByFollowedUserIdAndFollowingUserId(3, 1)).thenReturn(false);

        assertTrue(userFollowService.isFollowing(1, 2));
        assertFalse(userFollowService.isFollowing(1, 3));
    }

    @Test
    void getFollowers_hidesPrivateFollowersUnlessIncluded() {
        sam.setPrivacy(UserPrivacy.PRIVATE);
        when(userFollowRepository.findByFollowedUserIdOrderByCreatedAtDesc(1))
                .thenReturn(List.of(new UserFollow(olivia, john), new UserFollow(sam, john)));

        assertEquals(List.of(olivia), userFollowService.getFollowers(1, false));
        assertEquals(List.of(olivia, sam), userFollowService.getFollowers(1, true));
    }

    @Test
    void getFollowing_returnsFollowedUsers() {
        when(userFollowRepository.findByFollowingUserIdOrderByCreatedAtDesc(1))
                .thenReturn(List.of(new UserFollow(john, olivia)));

        assertEquals(List.of(olivia), userFollowService.getFollowing(1));
    }
}
