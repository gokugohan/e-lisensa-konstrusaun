-- General settings (ADR 0031): the name, organisation line, support contacts and logo shown in the web app.
-- One row. The logo is small (max 512 px PNG, re-encoded on upload), so it lives here, not in the file store.
create table branding (
    id            integer      primary key check (id = 1),
    app_name      varchar(60)  not null,
    org_line      varchar(120),             -- empty: the translated default ("MOP · Timor-Leste")
    support_email varchar(200),
    support_phone varchar(40),
    logo          bytea,                    -- null: the default logo shipped with the web app
    logo_version  integer      not null default 0,
    updated_at    timestamp with time zone,
    updated_by    varchar(64)
);
insert into branding (id, app_name) values (1, 'e-Lisensa');
