package com.nexusai.common;

import com.nexusai.document.DocumentRecord;
import java.util.Objects;

/** Single place for the document visibility rules (Private / Restricted / Workspace). */
public final class DocAccess {
    private DocAccess() {}

    public static boolean canRead(DocumentRecord d, String displayName, String role) {
        if ("Private".equalsIgnoreCase(d.getAccessLevel())) {
            return Objects.equals(d.getOwnerName(), displayName);
        }
        if ("Restricted".equalsIgnoreCase(d.getAccessLevel())) {
            return Objects.equals(d.getOwnerName(), displayName) || d.getAllowedRoles().contains(role);
        }
        return true;
    }

    public static boolean isAdmin(String role) {
        return role != null && role.toLowerCase().contains("administrator");
    }
}
