package com.nexusai.auth;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
@Document(collection="auth_users")
public class AuthUser {
 @Id private String id; @Indexed(unique=true) private String email; private String passwordHash; private String displayName; private String role; private String workspaceId; private boolean enabled=true; private Instant createdAt=Instant.now();
 public AuthUser(){} public AuthUser(String email,String passwordHash,String displayName,String role,String workspaceId){this.email=email;this.passwordHash=passwordHash;this.displayName=displayName;this.role=role;this.workspaceId=workspaceId;}
 public String getId(){return id;} public String getEmail(){return email;} public String getPasswordHash(){return passwordHash;} public String getDisplayName(){return displayName;} public String getRole(){return role;} public String getWorkspaceId(){return workspaceId;} public boolean isEnabled(){return enabled;} public Instant getCreatedAt(){return createdAt;}
 public void setDisplayName(String v){displayName=v;} public void setPasswordHash(String v){passwordHash=v;} public void setRole(String v){role=v;} public void setEnabled(boolean v){enabled=v;}
}
