CREATE TABLE IF NOT EXISTS profiles (id uuid PRIMARY KEY, "name" VARCHAR(64) NOT NULL, avatar_url TEXT NULL, email VARCHAR(256) NOT NULL, permissions VARCHAR(32)[] NOT NULL, administrator BOOLEAN DEFAULT FALSE NOT NULL, created_at TIMESTAMP NOT NULL, "updated_At" TIMESTAMP NOT NULL);
ALTER TABLE profiles ADD CONSTRAINT profiles_name_unique UNIQUE ("name");
ALTER TABLE profiles ADD CONSTRAINT profiles_email_unique UNIQUE (email);
