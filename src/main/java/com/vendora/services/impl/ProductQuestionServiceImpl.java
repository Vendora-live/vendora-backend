package com.vendora.services.impl;

import com.vendora.dto.response.DtoProductQuestion;
import com.vendora.entities.Product;
import com.vendora.entities.ProductQuestion;
import com.vendora.entities.User;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.mapper.ProductQuestionMapper;
import com.vendora.repositories.ProductQuestionRepository;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.services.IProductQuestionService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductQuestionServiceImpl implements IProductQuestionService {

    private final ProductQuestionRepository questionRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final ProductQuestionMapper questionMapper;

    @Override
    @Transactional
    public DtoProductQuestion askQuestion(Long productId, String questionText, Long userId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString())));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        ProductQuestion question = new ProductQuestion();
        question.setProduct(product);
        question.setAskedBy(user);
        question.setQuestionText(questionText);

        return questionMapper.toDto(questionRepository.save(question));
    }

    @Override
    @Transactional
    public DtoProductQuestion answerQuestion(Long questionId, String answerText, Long userId) {
        ProductQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.QUESTION_NOT_FOUND, questionId.toString())));

        Long storeOwnerId = question.getProduct().getStore().getOwner().getId();
        if (!storeOwnerId.equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.QUESTION_STORE_MISMATCH, questionId.toString()));
        }

        if (question.getAnswerText() != null) {
            throw new BaseException(new ErrorMessage(MessageType.QUESTION_ALREADY_ANSWERED, questionId.toString()));
        }

        User answerer = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        question.setAnswerText(answerText);
        question.setAnsweredBy(answerer);
        question.setAnsweredAt(LocalDateTime.now());

        return questionMapper.toDto(questionRepository.save(question));
    }

    @Override
    public RestPageableEntity<DtoProductQuestion> getProductQuestions(Long productId, RestPageableRequest request) {
        Pageable pageable = PagerUtil.toPageable(request);
        Page<ProductQuestion> page = questionRepository.findByProductIdOrderByCreatedAtDesc(productId, pageable);
        List<DtoProductQuestion> dtos = page.getContent().stream().map(questionMapper::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtos);
    }

    @Override
    public RestPageableEntity<DtoProductQuestion> getStoreQuestions(Long storeId, Long userId, RestPageableRequest request) {
        verifyStoreOwnership(storeId, userId);
        Pageable pageable = PagerUtil.toPageable(request);
        Page<ProductQuestion> page = questionRepository.findByProductStoreIdOrderByCreatedAtDesc(storeId, pageable);
        List<DtoProductQuestion> dtos = page.getContent().stream().map(questionMapper::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtos);
    }

    @Override
    public RestPageableEntity<DtoProductQuestion> getPendingStoreQuestions(Long storeId, Long userId, RestPageableRequest request) {
        verifyStoreOwnership(storeId, userId);
        Pageable pageable = PagerUtil.toPageable(request);
        Page<ProductQuestion> page = questionRepository.findByProductStoreIdAndAnswerTextIsNullOrderByCreatedAtDesc(storeId, pageable);
        List<DtoProductQuestion> dtos = page.getContent().stream().map(questionMapper::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtos);
    }

    private void verifyStoreOwnership(Long storeId, Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));
        if (user.getStore() == null || !user.getStore().getId().equals(storeId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }
    }
}
