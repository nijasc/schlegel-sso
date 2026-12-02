CREATE TABLE IF NOT EXISTS profiles (id uuid PRIMARY KEY, "name" VARCHAR(64) NOT NULL, avatar_url TEXT NULL, email VARCHAR(256) NOT NULL, permissions VARCHAR(32)[] NOT NULL, administrator BOOLEAN DEFAULT FALSE NOT NULL, password_hash TEXT NULL, created_at TIMESTAMP NOT NULL, "updated_At" TIMESTAMP NOT NULL);
ALTER TABLE profiles ADD CONSTRAINT profiles_name_unique UNIQUE ("name");
ALTER TABLE profiles ADD CONSTRAINT profiles_email_unique UNIQUE (email);
CREATE TABLE IF NOT EXISTS passkeys (credential_id VARCHAR(1024) PRIMARY KEY, profile_id uuid NOT NULL, credential bytea NOT NULL, sign_count BIGINT DEFAULT 0 NOT NULL, created_at TIMESTAMP NOT NULL, CONSTRAINT fk_passkeys_profile_id__id FOREIGN KEY (profile_id) REFERENCES profiles(id) ON DELETE CASCADE ON UPDATE RESTRICT);
CREATE INDEX passkeys_profile_id ON passkeys (profile_id);
CREATE TABLE IF NOT EXISTS sessions (id uuid PRIMARY KEY, profile_id uuid NOT NULL, token_hash VARCHAR(64) NOT NULL, token_issued_at TIMESTAMP NOT NULL, token_expires_at TIMESTAMP NOT NULL, previous_token_hash VARCHAR(64) NULL, previous_token_expires_at TIMESTAMP NULL, signed_in_until TIMESTAMP NOT NULL, created_at TIMESTAMP NOT NULL, CONSTRAINT fk_sessions_profile_id__id FOREIGN KEY (profile_id) REFERENCES profiles(id) ON DELETE CASCADE ON UPDATE RESTRICT);
CREATE INDEX sessions_profile_id ON sessions (profile_id);
ALTER TABLE sessions ADD CONSTRAINT sessions_token_hash_unique UNIQUE (token_hash);
CREATE INDEX sessions_previous_token_hash ON sessions (previous_token_hash);
