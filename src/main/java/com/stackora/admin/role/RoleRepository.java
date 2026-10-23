package com.stackora.admin.role;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

public interface RoleRepository extends MongoRepository<RoleDocument, String> {

    @Query("{ 'appAccess.appId': ?0 }")
    List<RoleDocument> findByAppAccessAppId(String appId);
}
