package com.vendora.insight.web;

import com.vendora.shared.utils.RootEntity;

public interface IRestUserDeletionController {

    RootEntity<Void> deleteUserById(Long id);
}
