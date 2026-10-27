package com.joblens.authentication.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.InvalidCurrentPasswordException;
import com.joblens.authentication.domain.exception.NewPasswordSameAsCurrentException;
import com.joblens.authentication.domain.exception.UserNotFoundException;
import com.joblens.authentication.domain.repository.UserRepository;
import com.joblens.authentication.web.dto.response.UserResponse;
import com.joblens.cv.api.CvApi;
import com.joblens.searchprocess.api.SearchProcessApi;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final SearchProcessApi searchProcessApi;
    private final CvApi cvApi;

    @Transactional(readOnly = true)
    public UserResponse getAccount(AuthenticatedUser authenticatedUser) {
        User user = userRepository.findById(authenticatedUser.id())
                .orElseThrow(UserNotFoundException::new);
        return toResponse(user);
    }

    @Transactional
    public void changePassword(AuthenticatedUser authenticatedUser, String currentPassword, String newPassword) {
        User user = userRepository.findById(authenticatedUser.id())
                .orElseThrow(UserNotFoundException::new);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        if (newPassword.equals(currentPassword)) {
            throw new NewPasswordSameAsCurrentException();
        }
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenService.revokeAllForUser(user.getId());
    }

    @Transactional
    public void deleteAccount(AuthenticatedUser authenticatedUser, String password) {
        User user = userRepository.findById(authenticatedUser.id())
                .orElseThrow(UserNotFoundException::new);
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        // Search processes go BEFORE cvApi: search_process references cv.
        // TODO: analysis also references cv; once that module exists, delete its data before cvApi too.
        //  No ON DELETE CASCADE: every module deletes its own data manually.
        refreshTokenService.deleteAllForUser(user.getId());
        searchProcessApi.deleteAllForUser(user.getId());
        cvApi.deleteAllForUser(user.getId());
        userRepository.delete(user);
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getPublicId(), user.getEmail(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
