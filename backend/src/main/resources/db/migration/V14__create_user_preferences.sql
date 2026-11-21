-- Create user preferences table aligned with UserPreference entity.

CREATE TABLE user_preferences (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    user_id BIGINT NOT NULL,

    font_size VARCHAR(10) NOT NULL DEFAULT 'MEDIUM',
    simple_mode BOOLEAN NOT NULL DEFAULT FALSE,
    voice_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    high_contrast BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_user_preferences_user
        UNIQUE (user_id),

    CONSTRAINT fk_user_preferences_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE,

    CONSTRAINT ck_user_preferences_font_size
        CHECK (font_size IN ('SMALL', 'MEDIUM', 'LARGE'))
);
