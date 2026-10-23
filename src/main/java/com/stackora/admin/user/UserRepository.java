package com.stackora.admin.user;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

public interface UserRepository extends MongoRepository<UserDocument, String> {

    @Query("{ 'roleIds': ?0 }")
    List<UserDocument> findByRoleId(String roleId);
}
