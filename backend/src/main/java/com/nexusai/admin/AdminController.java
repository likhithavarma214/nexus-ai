package com.nexusai.admin;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.activity.ActivityRecord;
import com.nexusai.activity.ActivityRepository;
import com.nexusai.ai.LlmClient;
import com.nexusai.auth.AuthUser;
import com.nexusai.auth.AuthUserRepository;
import com.nexusai.common.DocAccess;
import com.nexusai.document.DocumentRecord;
import com.nexusai.document.DocumentRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class AdminController {
    public static final List<String> ROLES = List.of("Workspace administrator", "Workspace member");
    private static final String PW_CHARS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final AuthUserRepository users;
    private final ActivityRepository activities;
    private final ActivityLogService activity;
    private final DocumentRepository documents;
    private final LlmClient llm;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();

    @Value("${nexus.storage-quota-bytes:10737418240}") private long quota;

    public AdminController(AuthUserRepository users, ActivityRepository activities, ActivityLogService activity,
                           DocumentRepository documents, LlmClient llm) {
        this.users = users;
        this.activities = activities;
        this.activity = activity;
        this.documents = documents;
        this.llm = llm;
    }

    public record InviteRequest(String name, String email, String role) {}
    public record UpdateUser(String role, Boolean enabled) {}

    /** Visible to every signed-in member (used by the profile drawer). */
    @GetMapping("/workspace/members")
    public List<Map<String, Object>> members(@RequestAttribute("nexus.workspaceId") String workspace) {
        return users.findByWorkspaceIdOrderByCreatedAtAsc(workspace).stream().filter(AuthUser::isEnabled).map(AdminController::publicUser).toList();
    }

    @GetMapping("/admin/overview")
    public Map<String, Object> overview(@RequestAttribute("nexus.workspaceId") String workspace, @RequestAttribute("nexus.role") String role) {
        requireAdmin(role);
        List<DocumentRecord> docs = documents.findByWorkspaceIdOrderByCreatedAtDesc(workspace);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("members", users.findByWorkspaceIdOrderByCreatedAtAsc(workspace).stream().map(AdminController::adminUser).toList());
        out.put("roles", ROLES);
        out.put("documents", docs.size());
        out.put("storageBytes", docs.stream().mapToLong(DocumentRecord::getSizeBytes).sum());
        out.put("storageQuotaBytes", quota);
        out.put("privateDocuments", docs.stream().filter(d -> "Private".equalsIgnoreCase(d.getAccessLevel())).count());
        out.put("restrictedDocuments", docs.stream().filter(d -> "Restricted".equalsIgnoreCase(d.getAccessLevel())).count());
        out.put("aiModel", llm.model());
        out.put("aiConfigured", llm.configured());
        out.put("aiReachable", llm.configured() && llm.reachable());
        return out;
    }

    @PostMapping("/admin/users")
    public Map<String, Object> invite(@RequestBody InviteRequest req, @RequestAttribute("nexus.workspaceId") String workspace,
                                      @RequestAttribute("nexus.role") String role, @RequestAttribute("nexus.displayName") String actor) {
        requireAdmin(role);
        String name = req.name() == null ? "" : req.name().trim();
        String email = req.email() == null ? "" : req.email().trim().toLowerCase();
        if (name.length() < 2 || name.length() > 80) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a name (2–80 characters)");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address");
        String newRole = req.role() == null ? "Workspace member" : req.role();
        if (!ROLES.contains(newRole)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role");
        if (users.existsByEmailIgnoreCase(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with this email already exists");
        StringBuilder pw = new StringBuilder();
        for (int i = 0; i < 14; i++) pw.append(PW_CHARS.charAt(random.nextInt(PW_CHARS.length())));
        AuthUser saved = users.save(new AuthUser(email, encoder.encode(pw), name, newRole, workspace));
        activity.record(workspace, "Member added", name + " (" + newRole + ")", "admin", actor);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", adminUser(saved));
        out.put("temporaryPassword", pw.toString()); // shown once; the member should change it after first sign-in
        return out;
    }

    @PatchMapping("/admin/users/{id}")
    public Map<String, Object> update(@PathVariable String id, @RequestBody UpdateUser req, @RequestAttribute("nexus.workspaceId") String workspace,
                                      @RequestAttribute("nexus.role") String role, @RequestAttribute("nexus.email") String selfEmail,
                                      @RequestAttribute("nexus.displayName") String actor) {
        requireAdmin(role);
        AuthUser u = users.findById(id).filter(x -> workspace.equals(x.getWorkspaceId()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if (u.getEmail().equalsIgnoreCase(selfEmail)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't change your own role or disable your own account");
        }
        if (req.role() != null) {
            if (!ROLES.contains(req.role())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role");
            u.setRole(req.role());
        }
        if (req.enabled() != null) u.setEnabled(req.enabled());
        AuthUser saved = users.save(u);
        activity.record(workspace, "Member updated", saved.getDisplayName() + " → " + saved.getRole() + (saved.isEnabled() ? "" : " (disabled)"), "admin", actor);
        return adminUser(saved);
    }

    @GetMapping("/admin/audit")
    public List<Map<String, Object>> audit(@RequestAttribute("nexus.workspaceId") String workspace, @RequestAttribute("nexus.role") String role,
                                           @RequestParam(defaultValue = "100") int limit) {
        requireAdmin(role);
        return activities.findByWorkspaceIdOrderByCreatedAtDesc(workspace, PageRequest.of(0, Math.max(1, Math.min(limit, 300)))).stream()
            .map(AdminController::auditRow).toList();
    }

    private static Map<String, Object> auditRow(ActivityRecord a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("title", a.getTitle());
        m.put("detail", a.getDetail());
        m.put("type", a.getType());
        m.put("actor", a.getActor() == null ? "System" : a.getActor());
        m.put("createdAt", a.getCreatedAt());
        return m;
    }

    private static Map<String, Object> publicUser(AuthUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getDisplayName());
        m.put("role", u.getRole());
        return m;
    }

    private static Map<String, Object> adminUser(AuthUser u) {
        Map<String, Object> m = publicUser(u);
        m.put("email", u.getEmail());
        m.put("enabled", u.isEnabled());
        m.put("createdAt", u.getCreatedAt() == null ? Instant.EPOCH : u.getCreatedAt());
        return m;
    }

    private static void requireAdmin(String role) {
        if (!DocAccess.isAdmin(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only workspace administrators can open this area");
    }
}
