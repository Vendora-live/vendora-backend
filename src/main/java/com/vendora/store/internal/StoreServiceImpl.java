package com.vendora.store.internal;

import com.vendora.store.dto.DtoStoreRequest;
import com.vendora.store.dto.DtoStore;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IUserService;
import com.vendora.store.IStoreService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StoreServiceImpl implements IStoreService {

    private final StoreRepository storeRepository;
    private final IUserService userService;
    private final StoreMapper storeMapper;
    private final CorporateUpdateRequestRepository corporateUpdateRequestRepository;

    @Override
    @Transactional
    public DtoStore createStore(DtoStoreRequest input, Long authenticatedUserId) {
        User owner = userService.findUser(authenticatedUserId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.OWNER_NOT_FOUND, authenticatedUserId.toString())));

        if (owner.getRoleType() != RoleType.CORPORATE) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_CORPORATE_AUTH, authenticatedUserId.toString()));
        }

        Store store = new Store();
        store.setName(input.getName());
        store.setStatus("ACTIVE");
        store.setOwner(owner);

        return storeMapper.toDto(storeRepository.save(store));
    }

    private Store getStoreIfOwner(Long storeId, Long userId) {
        Store store = storeRepository.findByIdAndOwnerId(storeId, userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, storeId.toString())));

        if (!store.getOwner().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.STORE_OWNER_MISMATCH, storeId.toString()));
        }

        return store;
    }

    @Override
    public DtoStore findStoreById(Long id) {
        Store store = storeRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, id.toString())));
        return storeMapper.toDto(store);
    }

    @Override
    public RestPageableEntity<DtoStore> findAllStores(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Store> storePage = storeRepository.findAll(pageable);

        List<DtoStore> dtoList = storePage.getContent().stream()
                .map(storeMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(storePage, dtoList);
    }

    @Override
    @Transactional
    public DtoStore updateStoreById(Long id, DtoStoreRequest input, Long authenticatedUserId) {
        Store store = getStoreIfOwner(id, authenticatedUserId);
        store.setName(input.getName());
        return storeMapper.toDto(storeRepository.save(store));
    }

    @Override
    @Transactional
    public void deleteStoreById(Long id, Long authenticatedUserId) {
        Store store = getStoreIfOwner(id, authenticatedUserId);
        storeRepository.delete(store);
    }

    @Override
    public RestPageableEntity<DtoStore> findMyStores(Long authenticatedUserId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Store> storePage = storeRepository.findAllByOwnerId(authenticatedUserId, pageable);

        List<DtoStore> dtoList = storePage.getContent().stream()
                .map(storeMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(storePage, dtoList);
    }

    @Override
    @Transactional
    public DtoStore createStoreForCorporateUpgradeRole(User user, DtoStoreRequest input) {
        Store store = new Store();
        store.setName(input.getName());
        store.setStatus("ACTIVE");
        store.setOwner(user);

        return storeMapper.toDto(storeRepository.save(store));
    }

    @Override
    public Optional<Store> findByOwnerId(Long userId) {
        return storeRepository.findByOwnerId(userId);
    }

    @Override
    public Optional<Store> findFirstByOwnerId(Long userId) {
        return storeRepository.findAllByOwnerId(userId, Pageable.unpaged()).getContent().stream().findFirst();
    }

    @Override
    public Store getStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, storeId.toString())));
    }

    @Override
    public Optional<Store> findOwnedStore(Long storeId, Long userId) {
        return storeRepository.findByIdAndOwnerId(storeId, userId);
    }

    @Override
    public boolean isOwner(Long storeId, Long userId) {
        return storeRepository.existsByIdAndOwnerId(storeId, userId);
    }

    @Override
    public void deleteForUser(Long userId) {
        corporateUpdateRequestRepository.deleteAllByUserId(userId);
        storeRepository.findByOwnerId(userId).ifPresent(storeRepository::delete);
    }
}
