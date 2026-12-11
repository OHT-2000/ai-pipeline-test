package com.marketplace.selling.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository {

    List<Category> findActive();

    Optional<Category> findById(UUID id);
}
