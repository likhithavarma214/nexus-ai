package com.nexusai.auth;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface AuthUserRepository extends MongoRepository<AuthUser,String>{Optional<AuthUser> findByEmailIgnoreCase(String email); boolean existsByEmailIgnoreCase(String email); List<AuthUser> findByWorkspaceIdOrderByCreatedAtAsc(String workspaceId);}
