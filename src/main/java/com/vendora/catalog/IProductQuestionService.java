package com.vendora.catalog;

import com.vendora.catalog.dto.DtoProductQuestion;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IProductQuestionService {

    DtoProductQuestion askQuestion(Long productId, String questionText, Long userId);

    DtoProductQuestion answerQuestion(Long questionId, String answerText, Long userId);

    RestPageableEntity<DtoProductQuestion> getProductQuestions(Long productId, RestPageableRequest request);

    RestPageableEntity<DtoProductQuestion> getStoreQuestions(Long storeId, Long userId, RestPageableRequest request);

    RestPageableEntity<DtoProductQuestion> getPendingStoreQuestions(Long storeId, Long userId, RestPageableRequest request);

    long countUnansweredByStoreId(Long storeId);
}
