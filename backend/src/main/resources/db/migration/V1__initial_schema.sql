CREATE TABLE IF NOT EXISTS users (
    id CHAR(36) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    last_login_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_email (email),
    KEY idx_users_status_created (status, created_at),
    CONSTRAINT chk_users_status CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DELETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS user_profiles (
    user_id CHAR(36) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    locale VARCHAR(20) NOT NULL DEFAULT 'en',
    time_zone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id),
    CONSTRAINT fk_user_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS categories (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NULL,
    name VARCHAR(80) NOT NULL,
    icon VARCHAR(64) NULL,
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_categories_owner_name (owner_id, name),
    CONSTRAINT fk_categories_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_categories_system_owner CHECK ((is_system = TRUE AND owner_id IS NULL) OR (is_system = FALSE AND owner_id IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS folders (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    parent_folder_id CHAR(36) NULL,
    name VARCHAR(120) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_folders_owner_parent_name (owner_id, parent_folder_id, name),
    KEY idx_folders_parent (parent_folder_id),
    CONSTRAINT fk_folders_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_folders_parent FOREIGN KEY (parent_folder_id) REFERENCES folders (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS documents (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    category_id CHAR(36) NULL,
    folder_id CHAR(36) NULL,
    title VARCHAR(240) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    storage_key VARCHAR(180) NOT NULL,
    encrypted_data_key VARBINARY(512) NOT NULL,
    encryption_key_version VARCHAR(80) NOT NULL,
    mime_type VARCHAR(127) NOT NULL,
    file_extension VARCHAR(12) NOT NULL,
    size_bytes BIGINT UNSIGNED NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    extracted_text_ciphertext MEDIUMBLOB NULL,
    expiry_date DATE NULL,
    document_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    is_favorite BOOLEAN NOT NULL DEFAULT FALSE,
    last_accessed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_documents_storage_key (storage_key),
    KEY idx_documents_owner_status_created (owner_id, document_status, created_at),
    KEY idx_documents_owner_expiry (owner_id, expiry_date),
    KEY idx_documents_owner_hash (owner_id, sha256),
    KEY idx_documents_owner_accessed (owner_id, last_accessed_at),
    KEY idx_documents_category (category_id),
    KEY idx_documents_folder (folder_id),
    FULLTEXT KEY ft_documents_title (title),
    CONSTRAINT fk_documents_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT fk_documents_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE SET NULL,
    CONSTRAINT fk_documents_folder FOREIGN KEY (folder_id) REFERENCES folders (id) ON DELETE SET NULL,
    CONSTRAINT chk_documents_size CHECK (size_bytes > 0),
    CONSTRAINT chk_documents_status CHECK (document_status IN ('ACTIVE', 'ARCHIVED', 'TRASHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS tags (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    name VARCHAR(60) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_tags_owner_name (owner_id, name),
    CONSTRAINT fk_tags_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS document_tags (
    document_id CHAR(36) NOT NULL,
    tag_id CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (document_id, tag_id),
    KEY idx_document_tags_tag (tag_id),
    CONSTRAINT fk_document_tags_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_tags_tag FOREIGN KEY (tag_id) REFERENCES tags (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS document_versions (
    id CHAR(36) NOT NULL,
    document_id CHAR(36) NOT NULL,
    version_number INT UNSIGNED NOT NULL,
    storage_key VARCHAR(180) NOT NULL,
    encrypted_data_key VARBINARY(512) NOT NULL,
    encryption_key_version VARCHAR(80) NOT NULL,
    sha256 CHAR(64) NOT NULL,
    size_bytes BIGINT UNSIGNED NOT NULL,
    change_note VARCHAR(500) NULL,
    created_by CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_document_versions_number (document_id, version_number),
    UNIQUE KEY uk_document_versions_storage_key (storage_key),
    CONSTRAINT fk_document_versions_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_versions_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT chk_document_versions_number CHECK (version_number > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS family_groups (
    id CHAR(36) NOT NULL,
    name VARCHAR(120) NOT NULL,
    created_by CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_family_groups_creator (created_by),
    CONSTRAINT fk_family_groups_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS family_memberships (
    id CHAR(36) NOT NULL,
    family_group_id CHAR(36) NOT NULL,
    user_id CHAR(36) NULL,
    invited_email VARCHAR(254) NULL,
    invite_token_hash CHAR(64) NULL,
    role ENUM('OWNER', 'ADMIN', 'EDITOR', 'VIEWER') NOT NULL DEFAULT 'VIEWER',
    membership_status ENUM('INVITED', 'ACTIVE', 'REVOKED') NOT NULL DEFAULT 'INVITED',
    invited_by CHAR(36) NOT NULL,
    joined_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_family_memberships_group_user (family_group_id, user_id),
    UNIQUE KEY uk_family_memberships_invite_hash (invite_token_hash),
    KEY idx_family_memberships_user_status (user_id, membership_status),
    CONSTRAINT fk_family_memberships_group FOREIGN KEY (family_group_id) REFERENCES family_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_family_memberships_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_family_memberships_inviter FOREIGN KEY (invited_by) REFERENCES users (id),
    CONSTRAINT chk_family_memberships_invitee CHECK (user_id IS NOT NULL OR invited_email IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS sharing_permissions (
    id CHAR(36) NOT NULL,
    document_id CHAR(36) NOT NULL,
    granted_by CHAR(36) NOT NULL,
    granted_to CHAR(36) NOT NULL,
    permission ENUM('VIEWER', 'EDITOR') NOT NULL,
    expires_at DATETIME(6) NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_sharing_document_recipient (document_id, granted_to),
    KEY idx_sharing_recipient_expiry (granted_to, expires_at, revoked_at),
    CONSTRAINT fk_sharing_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_sharing_grantor FOREIGN KEY (granted_by) REFERENCES users (id),
    CONSTRAINT fk_sharing_recipient FOREIGN KEY (granted_to) REFERENCES users (id),
    CONSTRAINT chk_sharing_not_self CHECK (granted_by <> granted_to)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS notifications (
    id CHAR(36) NOT NULL,
    user_id CHAR(36) NOT NULL,
    notification_type VARCHAR(60) NOT NULL,
    title VARCHAR(180) NOT NULL,
    body VARCHAR(1000) NOT NULL,
    resource_type VARCHAR(60) NULL,
    resource_id CHAR(36) NULL,
    read_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_notifications_user_unread (user_id, read_at, created_at),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS expiry_reminders (
    id CHAR(36) NOT NULL,
    document_id CHAR(36) NOT NULL,
    user_id CHAR(36) NOT NULL,
    days_before_expiry SMALLINT UNSIGNED NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    last_sent_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_expiry_reminders_document_interval (document_id, user_id, days_before_expiry),
    KEY idx_expiry_reminders_due (enabled, days_before_expiry, last_sent_at),
    CONSTRAINT fk_expiry_reminders_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_expiry_reminders_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_expiry_reminders_interval CHECK (days_before_expiry > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS audit_logs (
    id CHAR(36) NOT NULL,
    actor_user_id CHAR(36) NULL,
    action VARCHAR(80) NOT NULL,
    resource_type VARCHAR(60) NOT NULL,
    resource_id CHAR(36) NULL,
    ip_address VARBINARY(16) NULL,
    metadata JSON NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_audit_actor_time (actor_user_id, created_at),
    KEY idx_audit_resource_time (resource_type, resource_id, created_at),
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS user_sessions (
    id CHAR(36) NOT NULL,
    user_id CHAR(36) NOT NULL,
    refresh_token_hash VARCHAR(64) NOT NULL,
    user_agent VARCHAR(512) NULL,
    ip_address VARBINARY(16) NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_sessions_token_hash (refresh_token_hash),
    KEY idx_user_sessions_user_expiry (user_id, expires_at, revoked_at),
    CONSTRAINT fk_user_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS emergency_access (
    id CHAR(36) NOT NULL,
    owner_user_id CHAR(36) NOT NULL,
    trusted_user_id CHAR(36) NULL,
    trusted_email VARCHAR(254) NOT NULL,
    access_status ENUM('PENDING', 'APPROVED', 'DENIED', 'REVOKED', 'EXPIRED') NOT NULL DEFAULT 'PENDING',
    requested_at DATETIME(6) NULL,
    approved_at DATETIME(6) NULL,
    access_starts_at DATETIME(6) NULL,
    access_expires_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_emergency_access_owner_status (owner_user_id, access_status),
    KEY idx_emergency_access_trusted_status (trusted_user_id, access_status),
    CONSTRAINT fk_emergency_access_owner FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_emergency_access_trusted FOREIGN KEY (trusted_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS checklists (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    title VARCHAR(180) NOT NULL,
    description VARCHAR(1000) NULL,
    due_date DATE NULL,
    checklist_status ENUM('OPEN', 'COMPLETED', 'ARCHIVED') NOT NULL DEFAULT 'OPEN',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_checklists_owner_status_due (owner_id, checklist_status, due_date),
    CONSTRAINT fk_checklists_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS checklist_items (
    id CHAR(36) NOT NULL,
    checklist_id CHAR(36) NOT NULL,
    document_id CHAR(36) NULL,
    label VARCHAR(240) NOT NULL,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    position INT UNSIGNED NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_checklist_items_order (checklist_id, position),
    CONSTRAINT fk_checklist_items_checklist FOREIGN KEY (checklist_id) REFERENCES checklists (id) ON DELETE CASCADE,
    CONSTRAINT fk_checklist_items_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS important_dates (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    document_id CHAR(36) NULL,
    title VARCHAR(180) NOT NULL,
    event_date DATE NOT NULL,
    date_type VARCHAR(60) NOT NULL,
    reminder_days_before SMALLINT UNSIGNED NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_important_dates_owner_date (owner_id, event_date),
    CONSTRAINT fk_important_dates_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_important_dates_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS warranty_records (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    document_id CHAR(36) NULL,
    product_name VARCHAR(180) NOT NULL,
    retailer VARCHAR(180) NULL,
    purchase_date DATE NULL,
    warranty_expiry_date DATE NULL,
    purchase_amount DECIMAL(13, 2) NULL,
    currency CHAR(3) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_warranty_owner_expiry (owner_id, warranty_expiry_date),
    CONSTRAINT fk_warranty_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_warranty_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE SET NULL,
    CONSTRAINT chk_warranty_amount CHECK (purchase_amount IS NULL OR purchase_amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS document_relationships (
    id CHAR(36) NOT NULL,
    source_document_id CHAR(36) NOT NULL,
    target_document_id CHAR(36) NOT NULL,
    relationship_type VARCHAR(60) NOT NULL,
    created_by CHAR(36) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_document_relationship_pair (source_document_id, target_document_id, relationship_type),
    KEY idx_document_relationship_target (target_document_id),
    CONSTRAINT fk_document_relationship_source FOREIGN KEY (source_document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_relationship_target FOREIGN KEY (target_document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_relationship_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT chk_document_relationship_not_self CHECK (source_document_id <> target_document_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS secure_share_links (
    id CHAR(36) NOT NULL,
    document_id CHAR(36) NOT NULL,
    created_by CHAR(36) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    permission ENUM('VIEWER', 'EDITOR') NOT NULL DEFAULT 'VIEWER',
    expires_at DATETIME(6) NOT NULL,
    max_access_count INT UNSIGNED NULL,
    access_count INT UNSIGNED NOT NULL DEFAULT 0,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_secure_share_links_token (token_hash),
    KEY idx_secure_share_links_document_expiry (document_id, expires_at, revoked_at),
    CONSTRAINT fk_secure_share_links_document FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE CASCADE,
    CONSTRAINT fk_secure_share_links_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT chk_secure_share_links_expiry CHECK (expires_at > created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS backup_records (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    storage_key VARCHAR(180) NOT NULL,
    checksum_sha256 CHAR(64) NOT NULL,
    backup_status ENUM('PENDING', 'RUNNING', 'COMPLETED', 'FAILED', 'RESTORED') NOT NULL DEFAULT 'PENDING',
    started_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_backup_records_storage_key (storage_key),
    KEY idx_backup_records_owner_created (owner_id, created_at),
    CONSTRAINT fk_backup_records_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
