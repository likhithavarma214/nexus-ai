package com.nexusai.user;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
@Document(collection="user_profiles") public class UserProfile {
 @Id private String id; private String workspaceId; private String displayName; private String email; private String role; private Instant updatedAt;
 public UserProfile(){} public UserProfile(String workspaceId,String displayName,String email,String role){this.workspaceId=workspaceId;this.displayName=displayName;this.email=email;this.role=role;this.updatedAt=Instant.now();}
 public String getId(){return id;}public String getWorkspaceId(){return workspaceId;}public String getDisplayName(){return displayName;}public String getEmail(){return email;}public String getRole(){return role;}public Instant getUpdatedAt(){return updatedAt;}public void setDisplayName(String v){displayName=v;updatedAt=Instant.now();}public void setEmail(String v){email=v;updatedAt=Instant.now();}
}
