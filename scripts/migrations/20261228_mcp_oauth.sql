-- Spring Security OAuth authorization and consent storage for PostgreSQL.
BEGIN;

CREATE TABLE IF NOT EXISTS public.oauth2_authorization (
    id varchar(100) PRIMARY KEY,
    registered_client_id varchar(100) NOT NULL,
    principal_name varchar(200) NOT NULL,
    authorization_grant_type varchar(100) NOT NULL,
    authorized_scopes varchar(1000),
    attributes text,
    state varchar(500),
    authorization_code_value text,
    authorization_code_issued_at timestamptz,
    authorization_code_expires_at timestamptz,
    authorization_code_metadata text,
    access_token_value text,
    access_token_issued_at timestamptz,
    access_token_expires_at timestamptz,
    access_token_metadata text,
    access_token_type varchar(100),
    access_token_scopes varchar(1000),
    oidc_id_token_value text,
    oidc_id_token_issued_at timestamptz,
    oidc_id_token_expires_at timestamptz,
    oidc_id_token_metadata text,
    refresh_token_value text,
    refresh_token_issued_at timestamptz,
    refresh_token_expires_at timestamptz,
    refresh_token_metadata text,
    user_code_value text,
    user_code_issued_at timestamptz,
    user_code_expires_at timestamptz,
    user_code_metadata text,
    device_code_value text,
    device_code_issued_at timestamptz,
    device_code_expires_at timestamptz,
    device_code_metadata text
);

CREATE TABLE IF NOT EXISTS public.oauth2_authorization_consent (
    registered_client_id varchar(100) NOT NULL,
    principal_name varchar(200) NOT NULL,
    authorities varchar(1000) NOT NULL,
    PRIMARY KEY (registered_client_id, principal_name)
);

CREATE INDEX IF NOT EXISTS idx_oauth2_auth_code ON public.oauth2_authorization (authorization_code_value);
CREATE INDEX IF NOT EXISTS idx_oauth2_access_token ON public.oauth2_authorization (access_token_value);
CREATE INDEX IF NOT EXISTS idx_oauth2_refresh_token ON public.oauth2_authorization (refresh_token_value);
CREATE INDEX IF NOT EXISTS idx_oauth2_state ON public.oauth2_authorization (state);

-- OAuth credentials are for the backend database connection only.
ALTER TABLE public.oauth2_authorization ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.oauth2_authorization_consent ENABLE ROW LEVEL SECURITY;
REVOKE ALL PRIVILEGES ON TABLE public.oauth2_authorization, public.oauth2_authorization_consent FROM PUBLIC;

-- Supabase can grant its API roles privileges on new public tables by default.
-- These roles are absent on plain PostgreSQL installations.
DO '
DECLARE
    api_role name;
BEGIN
    FOR api_role IN
        SELECT rolname FROM pg_roles WHERE rolname IN (''anon'', ''authenticated'', ''service_role'')
    LOOP
        EXECUTE format(
            ''REVOKE ALL PRIVILEGES ON TABLE public.oauth2_authorization, public.oauth2_authorization_consent FROM %I'',
            api_role
        );
    END LOOP;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = ''fintrack_app'') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE
            ON TABLE public.oauth2_authorization, public.oauth2_authorization_consent TO fintrack_app;

        IF NOT EXISTS (
            SELECT 1 FROM pg_policies WHERE schemaname = ''public''
                AND tablename = ''oauth2_authorization'' AND policyname = ''fintrack_app_oauth_authorization''
        ) THEN
            CREATE POLICY fintrack_app_oauth_authorization ON public.oauth2_authorization
                FOR ALL TO fintrack_app USING (true) WITH CHECK (true);
        END IF;

        IF NOT EXISTS (
            SELECT 1 FROM pg_policies WHERE schemaname = ''public''
                AND tablename = ''oauth2_authorization_consent'' AND policyname = ''fintrack_app_oauth_consent''
        ) THEN
            CREATE POLICY fintrack_app_oauth_consent ON public.oauth2_authorization_consent
                FOR ALL TO fintrack_app USING (true) WITH CHECK (true);
        END IF;
    END IF;
END;';

COMMIT;
