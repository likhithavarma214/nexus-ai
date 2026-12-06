package com.nexusai.auth;
import org.springframework.boot.CommandLineRunner;import org.springframework.context.annotation.Bean;import org.springframework.context.annotation.Configuration;import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
@Configuration public class AuthSeed {@Bean CommandLineRunner seedDemoUser(AuthUserRepository users){return args->{if(!users.existsByEmailIgnoreCase("admin@nexus.ai")){users.save(new AuthUser("admin@nexus.ai",new BCryptPasswordEncoder().encode("Nexus@12345"),"Likhitha Varma","Workspace administrator","demo-workspace"));}};}}
