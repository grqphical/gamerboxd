package com.gamerboxd.gamerboxd.services;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserPrivacy;
import com.gamerboxd.gamerboxd.models.UserRole;
import com.gamerboxd.gamerboxd.repositories.NotificationRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;
import com.gamerboxd.gamerboxd.models.GameStatus;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@Service
public class UserService implements UserDetailsService {
    private static final int MIN_PASSWORD_LENGTH = 8;
    // BCrypt can't hash anything longer
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int MAX_EMAIL_LENGTH = 254;

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewCommentRepository reviewCommentRepository;
    private final NotificationRepository notificationRepository;
    private final UserFollowRepository userFollowRepository;

    public UserService(UserRepository userRepository, ReviewRepository reviewRepository,
            PasswordEncoder passwordEncoder, ReviewLikeRepository reviewLikeRepository,
            ReviewCommentRepository reviewCommentRepository, NotificationRepository notificationRepository,
            UserFollowRepository userFollowRepository) {
        this.reviewCommentRepository = reviewCommentRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.passwordEncoder = passwordEncoder;
        this.reviewLikeRepository = reviewLikeRepository;
        this.notificationRepository = notificationRepository;
        this.userFollowRepository = userFollowRepository;
        
    }

    public Optional<User> getUserById(int id) {
        return userRepository.findById(id);
    }

    public List<User> getAllUsers() {
        return userRepository.findAll(Sort.by("id"));
    }

    public List<User> searchUsers(String query) {
        return userRepository.findByUsernameContainingIgnoreCase(query, Sort.by("id"));
    }

    public List<User> sortByID(List<User> users, boolean ascending) {
        Comparator<User> comparator = Comparator.comparingInt(User::getId);
        return users.stream()
                .sorted(ascending ? comparator : comparator.reversed())
                .toList();
    }

    @Transactional
    public void deleteUser(int id) { // Used in admin panel and later self account deletion
        // Likes and comments reference both reviews and users, so they go first
        reviewLikeRepository.deleteByReviewUserId(id);
        reviewCommentRepository.deleteByReviewUserId(id);
        reviewLikeRepository.deleteByUserId(id);
        reviewCommentRepository.deleteByUserId(id);
        reviewRepository.deleteAll(reviewRepository.findAllByUserIdOrderByCreatedAtDesc(id));
        userFollowRepository.deleteByFollowedUserId(id);
        userFollowRepository.deleteByFollowingUserId(id);
        notificationRepository.deleteAllByUser_Id(id);
        userRepository.deleteById(id);
    }

    private User getExistingUser(int id) {
        return getUserById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "User not found with ID: " + id));
    }

    public void toggleRole(int id) { // Used in admin panel exclusively
        final User user = getExistingUser(id);
        user.setRole(user.getRole() == UserRole.ADMIN ? UserRole.USER : UserRole.ADMIN);
        userRepository.save(user);
    }

    public void editDescription(int id, String description) {
        final User user = getExistingUser(id);
        user.setDescription(description);
        userRepository.save(user);
    }

    /**
     * Validates and saves a new user. Throws IllegalArgumentException if invalid.
     */
    public User register(String username, String email, String password) {
        String cleanUsername = username == null ? "" : username.trim();
        String cleanEmail = normalizeEmail(email);
        validate(cleanUsername, cleanEmail, password);

        try {
            return userRepository.save(new User(0, cleanUsername, cleanEmail, passwordEncoder.encode(password),
                    UserRole.USER));
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another sign-up using the same username or email
            throw new IllegalArgumentException("That username or email is already taken.");
        }
    }

    /**
     * Validates and saves a new user. Throws IllegalArgumentException if invalid.
     */
    public User registerWithSteam(String username, String email, String password, String steamId) {
        String cleanUsername = username == null ? "" : username.trim();
        String cleanEmail = normalizeEmail(email);
        validate(cleanUsername, cleanEmail, password);

        try {
            User newUser = new User(0, cleanUsername, cleanEmail, passwordEncoder.encode(password),
                    UserRole.USER);
            newUser.setSteamID(steamId);
            return userRepository.save(newUser);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another sign-up using the same username or email
            throw new IllegalArgumentException("That username or email is already taken.");
        }
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(normalizeEmail(email))
                .map(AuthenticatedUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private void validate(String username, String email, String password) {
        if (!username.matches("[A-Za-z0-9_-]{3,30}")) {
            throw new IllegalArgumentException(
                    "Username must be 3-30 characters using only letters, numbers, underscores, and hyphens.");
        }
        if (email.length() > MAX_EMAIL_LENGTH || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("Password must be at most " + MAX_PASSWORD_BYTES + " bytes.");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("That username is already taken.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("That email is already registered.");
        }
    }

    /**
     * Updates a user from the user repository
     * Throws single IllegalArgumentException if any inputs are invalid
     */
    @Transactional 
    public void updateSettings(
            User user,
            String username, String email, String password,
            String privacy, String description, String pronouns) {
        String errorMessage = "";

        final String updatedUsername = username == null ? "" : username.trim();
        if (!updatedUsername.matches("[A-Za-z0-9_-]{3,30}")) {
            errorMessage += "- Username must be 3-30 characters using only letters, numbers, underscores, and hyphens.\n";
        }

        final String updatedEmail = normalizeEmail(email);
        if (updatedEmail.length() > MAX_EMAIL_LENGTH || !updatedEmail.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            errorMessage += "- Enter a valid email address.\n";
        }

        final boolean changingPassword = password != null && !password.isEmpty();

        if (changingPassword) {
            if (password.length() < MIN_PASSWORD_LENGTH) {
                errorMessage += "- Password must be at least " + MIN_PASSWORD_LENGTH + " characters.\n";
            } else if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
                errorMessage += "- Password must be at most " + MAX_PASSWORD_BYTES + " bytes.\n";
            }
        }

        final UserPrivacy updatedPrivacy = "private".equalsIgnoreCase(privacy)
                ? UserPrivacy.PRIVATE
                : UserPrivacy.PUBLIC;

        boolean becamePrivate = updatedPrivacy == UserPrivacy.PRIVATE && user.getPrivacy() != UserPrivacy.PRIVATE;

        final String updatedDescription = description != null ? description : "";
        if (updatedDescription.length() > User.MAX_DESCRIPTION_LENGTH) {
            errorMessage += "- Description must be shorter than " +
                    User.MAX_DESCRIPTION_LENGTH + " characters.\n";
        }

        final String updatedPronouns = pronouns != null ? pronouns : "";
        if (!updatedPronouns.isBlank() && !updatedPronouns.matches("[a-zA-Z]+/[a-zA-Z]+")) {
            errorMessage += "- Invalid pronoun format.\n";
        }

        if (errorMessage.isBlank()) {
            if (!updatedUsername.equalsIgnoreCase(user.getUsername())
                    && userRepository.existsByUsernameIgnoreCase(updatedUsername)) {
                errorMessage += "- That username is already taken.\n";
            }
            if (!updatedEmail.equals(user.getEmail())
                    && userRepository.existsByEmail(updatedEmail)) {
                errorMessage += "- That email is already registered.\n";
            }
        }

        if (!errorMessage.isBlank()) {
            throw new IllegalArgumentException(errorMessage);
        }

        if (changingPassword) {
            user.setPassword(passwordEncoder.encode(password));
        }

        user.setUsername(updatedUsername);
        user.setEmail(updatedEmail);
        user.setPrivacy(updatedPrivacy);
        user.setDescription(updatedDescription);
        user.setPronouns(updatedPronouns);

        try {
            userRepository.saveAndFlush(user);
            if (becamePrivate) {
                userFollowRepository.deleteByFollowedUserId(user.getId());
            }
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another sign-up using the same username or email (copied
            // from register)
            throw new IllegalArgumentException("- That username or email is already taken.");
        }
    }

    public boolean hasLinkedSteamAccount(String steamId) {
        return this.userRepository.existsBySteamID(steamId);
    }

    public void loginWithSteam(String steamId, HttpServletRequest request) {
        Optional<User> user = this.userRepository.findBySteamID(steamId);
        if (user.isEmpty())
            throw new RuntimeException("no user with SteamID found");

        AuthenticatedUser authenticatedUser = new AuthenticatedUser(user.get());

        Authentication authentication = new UsernamePasswordAuthenticationToken(
                authenticatedUser,
                null, // Credentials are typically null after authentication
                authenticatedUser.getAuthorities());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        HttpSession session = request.getSession(true);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
    }

    @Transactional
    public void linkSteamAccount(String steamId, int userId) {
        User user = userRepository.findById(userId).orElseThrow();
        user.setSteamID(steamId);
        userRepository.save(user);
    }

    @Transactional
    public void unlinkSteamAccount(int userId) {
        User user = userRepository.findById(userId).orElseThrow();
        user.setSteamID(null);
        userRepository.save(user);
    }

    public Optional<User> getUserByGoogleId(String googleId) {
        return userRepository.findByGoogleID(googleId);
    }

    public boolean isEmailRegistered(String email) {
        return userRepository.existsByEmail(normalizeEmail(email));
    }

    /**
     * Creates an account that signs in through Google. It gets a random password
     * nobody knows, the user can set a real one in settings.
     * Throws IllegalArgumentException if invalid.
     */
    public User registerWithGoogle(String username, String email, String googleId) {
        String cleanUsername = username == null ? "" : username.trim();
        String cleanEmail = normalizeEmail(email);
        String randomPassword = UUID.randomUUID().toString();
        validate(cleanUsername, cleanEmail, randomPassword);

        try {
            User newUser = new User(0, cleanUsername, cleanEmail, passwordEncoder.encode(randomPassword),
                    UserRole.USER);
            newUser.setGoogleID(googleId);
            return userRepository.save(newUser);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another sign-up using the same username, email or Google
            // account
            throw new IllegalArgumentException("That username or email is already taken.");
        }
    }

    /**
     * Throws IllegalArgumentException if the Google account belongs to another
     * user.
     */
    @Transactional
    public void linkGoogleAccount(String googleId, int userId) {
        Optional<User> owner = userRepository.findByGoogleID(googleId);
        if (owner.isPresent() && owner.get().getId() != userId) {
            throw new IllegalArgumentException("That Google account is already linked to another user.");
        }
        User user = userRepository.findById(userId).orElseThrow();
        user.setGoogleID(googleId);
        userRepository.save(user);
    }

    @Transactional
    public void unlinkGoogleAccount(int userId) {
        User user = userRepository.findById(userId).orElseThrow();
        user.setGoogleID(null);
        userRepository.save(user);
    }

    @Transactional
    public void setGameStatuses(int userId, Collection<Integer> gameIds, GameStatus status) {
        User user = userRepository.findById(userId).orElseThrow();
        for (int gameId : gameIds) {
            user.setGameStatus(gameId, status);
        }
    }

    public void refreshAuthenticatedUser(User user, HttpServletRequest request) {
        AuthenticatedUser principal = new AuthenticatedUser(user);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        request.getSession().setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
    }

    @Transactional
    public void deleteOwnAccount(int id, String confirmUsername) {
        User user = getExistingUser(id);
        if (confirmUsername == null || !user.getUsername().equals(confirmUsername.trim())) {
            throw new IllegalArgumentException("Type your username exactly to confirm.");
        }
        deleteUser(id);
    }

    /**
     * Exposed wrapper for saving to the UserRepository
     * Used in UserController.java
     */
    public User save(User user) {
        return userRepository.save(user);
    }
}
