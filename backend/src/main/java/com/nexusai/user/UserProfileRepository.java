package com.nexusai.user;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface UserProfileRepository extends MongoRepository<UserProfile,String>{Optional<UserProfile> findByEmailAndWorkspaceId(String email,String workspaceId);}
