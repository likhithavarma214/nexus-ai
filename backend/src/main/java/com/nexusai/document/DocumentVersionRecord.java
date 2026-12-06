package com.nexusai.document;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
@Document(collection="document_versions")
public class DocumentVersionRecord {
 @Id private String id; private String documentId; private String title; private String fileType; private long sizeBytes; private String storageKey; private int versionNumber; private Instant createdAt;
 public DocumentVersionRecord(){}
 public DocumentVersionRecord(String documentId,String title,String fileType,long sizeBytes,String storageKey,int versionNumber){this.documentId=documentId;this.title=title;this.fileType=fileType;this.sizeBytes=sizeBytes;this.storageKey=storageKey;this.versionNumber=versionNumber;this.createdAt=Instant.now();}
 public String getId(){return id;} public String getDocumentId(){return documentId;} public String getTitle(){return title;} public String getFileType(){return fileType;} public long getSizeBytes(){return sizeBytes;} public String getStorageKey(){return storageKey;} public int getVersionNumber(){return versionNumber;} public Instant getCreatedAt(){return createdAt;}
}
