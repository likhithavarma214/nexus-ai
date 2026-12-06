package com.nexusai.auth;
import java.nio.charset.StandardCharsets;import java.time.Instant;import java.util.Base64;import javax.crypto.Mac;import javax.crypto.spec.SecretKeySpec;import org.springframework.beans.factory.annotation.Value;import org.springframework.stereotype.Service;
@Service public class TokenService {
 @Value("${nexus.auth.jwt-secret}") private String secret; @Value("${nexus.auth.token-hours:12}") private long hours;
 private String sign(String data){try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
 public String issue(AuthUser u){long exp=Instant.now().plusSeconds(hours*3600).getEpochSecond();String payload=Base64.getUrlEncoder().withoutPadding().encodeToString((u.getEmail()+"\n"+u.getWorkspaceId()+"\n"+u.getRole()+"\n"+u.getDisplayName()+"\n"+exp).getBytes(StandardCharsets.UTF_8));return payload+"."+sign(payload);}
 public Claims verify(String token){try{String[] parts=token.split("\\.");if(parts.length!=2||!java.security.MessageDigest.isEqual(sign(parts[0]).getBytes(StandardCharsets.UTF_8),parts[1].getBytes(StandardCharsets.UTF_8)))return null;String[] v=new String(Base64.getUrlDecoder().decode(parts[0]),StandardCharsets.UTF_8).split("\\n",-1);if(v.length!=5||Long.parseLong(v[4])<Instant.now().getEpochSecond())return null;return new Claims(v[0],v[1],v[2],v[3]);}catch(Exception e){return null;}}
 public record Claims(String email,String workspaceId,String role,String displayName){}
}
