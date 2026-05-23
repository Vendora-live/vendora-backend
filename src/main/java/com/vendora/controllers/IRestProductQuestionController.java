package com.vendora.controllers;

import com.vendora.dto.request.DtoAnswerRequest;
import com.vendora.dto.request.DtoProductQuestionRequest;
import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RequestMapping("/api/questions")
public interface IRestProductQuestionController {

    @PostMapping
    RootEntity<DtoProductQuestion> askQuestion(
            @RequestBody DtoProductQuestionRequest request,
            @AuthenticationPrincipal UserDetails userDetails);

    @GetMapping("/product/{productId}")
    RootEntity<RestPageableEntity<DtoProductQuestion>> getProductQuestions(
            @PathVariable Long productId,
            @ModelAttribute RestPageableRequest request);

    @PutMapping("/{questionId}/answer")
    RootEntity<DtoProductQuestion> answerQuestion(
            @PathVariable Long questionId,
            @RequestBody DtoAnswerRequest request,
            @AuthenticationPrincipal UserDetails userDetails);

    @GetMapping("/store/{storeId}")
    RootEntity<RestPageableEntity<DtoProductQuestion>> getStoreQuestions(
            @PathVariable Long storeId,
            @ModelAttribute RestPageableRequest request,
            @AuthenticationPrincipal UserDetails userDetails);

    @GetMapping("/store/{storeId}/pending")
    RootEntity<RestPageableEntity<DtoProductQuestion>> getPendingStoreQuestions(
            @PathVariable Long storeId,
            @ModelAttribute RestPageableRequest request,
            @AuthenticationPrincipal UserDetails userDetails);
}
