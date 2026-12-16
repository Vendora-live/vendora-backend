package com.vendora.insight.web;

import com.vendora.insight.IUserDeletionService;
import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.web.RestBaseController;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class RestUserDeletionControllerImpl extends RestBaseController implements IRestUserDeletionController {

    private final IUserDeletionService userDeletionService;

    @DeleteMapping("/{id}")
    @Override
    public RootEntity<Void> deleteUserById(@PathVariable Long id) {
        userDeletionService.deleteUser(id);
        return ok();
    }
}
