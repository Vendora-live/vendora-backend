package com.vendora.controllers.impl;

import com.vendora.controllers.IRestProductQuestionController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoAnswerRequest;
import com.vendora.dto.request.DtoProductQuestionRequest;
import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.entities.User;
import com.vendora.services.IProductQuestionService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RestProductQuestionControllerImpl extends RestBaseController implements IRestProductQuestionController {

    private final IProductQuestionService questionService;

    @Override
    @PreAuthorize("hasRole('INDIVIDUAL')")
    public RootEntity<DtoProductQuestion> askQuestion(
            @Valid DtoProductQuestionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(questionService.askQuestion(request.getProductId(), request.getQuestionText(), getUserId(userDetails)));
    }

    @Override
    public RootEntity<RestPageableEntity<DtoProductQuestion>> getProductQuestions(
            Long productId, RestPageableRequest request) {
        return ok(questionService.getProductQuestions(productId, request));
    }

    @Override
    @PreAuthorize("hasRole('CORPORATE')")
    public RootEntity<DtoProductQuestion> answerQuestion(
            Long questionId,
            @Valid DtoAnswerRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(questionService.answerQuestion(questionId, request.getAnswerText(), getUserId(userDetails)));
    }

    @Override
    @PreAuthorize("hasRole('CORPORATE')")
    public RootEntity<RestPageableEntity<DtoProductQuestion>> getStoreQuestions(
            Long storeId, RestPageableRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(questionService.getStoreQuestions(storeId, getUserId(userDetails), request));
    }

    @Override
    @PreAuthorize("hasRole('CORPORATE')")
    public RootEntity<RestPageableEntity<DtoProductQuestion>> getPendingStoreQuestions(
            Long storeId, RestPageableRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ok(questionService.getPendingStoreQuestions(storeId, getUserId(userDetails), request));
    }

    private Long getUserId(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
