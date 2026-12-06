package com.nexusai.auth;
import java.io.IOException;import jakarta.servlet.FilterChain;import jakarta.servlet.ServletException;import jakarta.servlet.http.*;import java.util.Set;import org.springframework.http.HttpHeaders;import org.springframework.stereotype.Component;import org.springframework.web.filter.OncePerRequestFilter;
@Component public class AuthFilter extends OncePerRequestFilter {
 /** Only these endpoints are reachable without a token; /auth/me and everything else must be authenticated. */
 private static final Set<String> PUBLIC=Set.of("/api/v1/auth/login","/api/v1/auth/register");
 private final TokenService tokens;public AuthFilter(TokenService tokens){this.tokens=tokens;}
 @Override protected boolean shouldNotFilter(HttpServletRequest r){return "OPTIONS".equalsIgnoreCase(r.getMethod())||!r.getRequestURI().startsWith("/api/")||PUBLIC.contains(r.getRequestURI());}
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{String h=req.getHeader(HttpHeaders.AUTHORIZATION);TokenService.Claims c=h!=null&&h.startsWith("Bearer ")?tokens.verify(h.substring(7)):null;if(c==null){res.setStatus(401);res.setContentType("application/json");res.getWriter().write("{\"message\":\"Authentication required or session expired\"}");return;}req.setAttribute("nexus.email",c.email());req.setAttribute("nexus.workspaceId",c.workspaceId());req.setAttribute("nexus.role",c.role());req.setAttribute("nexus.displayName",c.displayName());chain.doFilter(req,res);}
}
