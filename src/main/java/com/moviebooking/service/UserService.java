package com.moviebooking.service;

import com.moviebooking.dto.UserRequest;
import com.moviebooking.dto.UserResponse;
import com.moviebooking.exception.BookingException;
import com.moviebooking.exception.ErrorCode;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.model.User;
import com.moviebooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService implements IUserService {

    private final UserRepository userRepository;

    @Override
    public UserResponse registerUser(UserRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BookingException(ErrorCode.USER_ALREADY_EXISTS);
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .build();

        try {
            User saved = userRepository.save(user);
            log.info("Registered new user: {} ({})", saved.getName(), saved.getId());
            return toResponse(saved);
        } catch (DataIntegrityViolationException e) {
            throw new BookingException(ErrorCode.USER_ALREADY_EXISTS);
        }
    }

    @Override
    public UserResponse getUserById(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.USER_NOT_FOUND));
        return toResponse(user);
    }

    @Override
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
