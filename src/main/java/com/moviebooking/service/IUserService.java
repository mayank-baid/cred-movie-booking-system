package com.moviebooking.service;

import com.moviebooking.dto.UserRequest;
import com.moviebooking.dto.UserResponse;

import java.util.List;

public interface IUserService {

    UserResponse registerUser(UserRequest request);

    UserResponse getUserById(String userId);

    List<UserResponse> getAllUsers();
}
