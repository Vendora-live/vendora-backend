package com.vendora.services;

import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IProductQuestionService {

    DtoProductQuestion askQuestion(Long productId, String questionText, Long userId);

    DtoProductQuestion answerQuestion(Long questionId, String answerText, Long userId);

    RestPageableEntity<DtoProductQuestion> getProductQuestions(Long productId, RestPageableRequest request);

    RestPageableEntity<DtoProductQuestion> getStoreQuestions(Long storeId, Long userId, RestPageableRequest request);

    RestPageableEntity<DtoProductQuestion> getPendingStoreQuestions(Long storeId, Long userId, RestPageableRequest request);
}
