package com.stackora.admin.app;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AppRepository extends MongoRepository<AppDocument, String> {
}
