package com.vendora.controllers.impl;

import com.vendora.controllers.IRestUserController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoPreferencesRequest;
import com.vendora.dto.request.DtoUserRequest;
import com.vendora.dto.response.DtoUser;
import com.vendora.enums.RoleType;
import com.vendora.services.IUserService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class RestUserControllerImpl extends RestBaseController implements IRestUserController {

    private final IUserService userService;

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoUser> findUserById(@PathVariable Long id) {
        return ok(userService.findUserById(id));
    }

    @GetMapping()
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoUser>> findAllUsers(@ModelAttribute RestPageableRequest request) {
        return ok(userService.findAllUsers(request));
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoUser> findUserByEmail(@PathVariable String email) {
        return ok(userService.findUserByEmail(email));
    }

    @GetMapping("/all-by-role")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoUser>> findAllUsersByRole(@RequestParam RoleType role, @ModelAttribute RestPageableRequest request) {
        return ok(userService.findAllUsersByRole(role, request));
    }

    @GetMapping("/search")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<RestPageableEntity<DtoUser>> searchUsersByEmail(@RequestParam String email, @ModelAttribute RestPageableRequest request) {
        return ok(userService.searchUsersByEmail(email, request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public RootEntity<DtoUser> updateUserById(@PathVariable Long id, @RequestBody DtoUserRequest input) {
        return ok(userService.updateUserById(id, input));
    }

    @DeleteMapping("/{id}")
    @Override
    public RootEntity<Void> deleteUserById(@PathVariable Long id) {
        userService.deleteUserById(id);
        return ok();
    }

    @PatchMapping("/me/preferences")
    @Override
    public RootEntity<Void> updateMyPreferences(@RequestBody DtoPreferencesRequest request) {
        userService.updateMyPreferences(request.getTheme(), request.getLanguage());
        return ok();
    }
}
