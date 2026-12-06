package com.nexusai.document;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
@Document(collection="documents")
@CompoundIndex(name="workspace_created_idx", def="{'workspaceId':1,'createdAt':-1}")
public class DocumentRecord {
 @Id private String id; private String workspaceId; private String title; private String fileType; private long sizeBytes; private String status; private String ownerName; private String storageKey; private Instant createdAt; private String accessLevel="Workspace"; private java.util.List<String> allowedRoles=new java.util.ArrayList<>(java.util.List.of("Workspace member")); private int versionNumber=1;
 public DocumentRecord() {}
 public DocumentRecord(String workspaceId,String title,String fileType,long sizeBytes,String status,String ownerName,String storageKey){this.workspaceId=workspaceId;this.title=title;this.fileType=fileType;this.sizeBytes=sizeBytes;this.status=status;this.ownerName=ownerName;this.storageKey=storageKey;this.createdAt=Instant.now();}
 public String getId(){return id;} public String getWorkspaceId(){return workspaceId;} public String getTitle(){return title;} public String getFileType(){return fileType;} public long getSizeBytes(){return sizeBytes;} public String getStatus(){return status;} public String getOwnerName(){return ownerName;} public String getStorageKey(){return storageKey;} public Instant getCreatedAt(){return createdAt;} public String getAccessLevel(){return accessLevel;} public java.util.List<String> getAllowedRoles(){return allowedRoles;} public int getVersionNumber(){return versionNumber;}
 public void setStatus(String status){this.status=status;} public void setOwnerName(String ownerName){this.ownerName=ownerName;} public void setTitle(String title){this.title=title;} public void setAccessLevel(String accessLevel){this.accessLevel=accessLevel;} public void setAllowedRoles(java.util.List<String> allowedRoles){this.allowedRoles=allowedRoles;} public void setStorageKey(String storageKey){this.storageKey=storageKey;} public void setSizeBytes(long sizeBytes){this.sizeBytes=sizeBytes;} public void setFileType(String fileType){this.fileType=fileType;} public void setVersionNumber(int versionNumber){this.versionNumber=versionNumber;}
}
