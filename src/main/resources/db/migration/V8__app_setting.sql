-- App-wide settings that belong to no portfolio (e.g. the database backup folder).

CREATE TABLE app_setting (
    id uuid NOT NULL,
    setting_key varchar(100) NOT NULL,
    setting_value text NOT NULL,
    created_at timestamp NOT NULL,
    updated_at timestamp NOT NULL,
    CONSTRAINT app_setting_pkey PRIMARY KEY (id),
    CONSTRAINT uk_app_setting_key UNIQUE (setting_key)
);
