package com.vendora.catalog.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.catalog.dto.DtoAnswerRequest;
import com.vendora.catalog.dto.DtoProductQuestionRequest;
import com.vendora.catalog.dto.DtoProductQuestion;
import com.vendora.account.domain.User;
import com.vendora.catalog.IProductQuestionService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
