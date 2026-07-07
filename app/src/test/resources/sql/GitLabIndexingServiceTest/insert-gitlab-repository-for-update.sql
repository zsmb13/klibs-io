-- Connected owner (GitLab group)
INSERT INTO public.scm_owner (provider, id_native, id, followers, updated_at, login, type, name, description, homepage,
                              twitter_handle, email, location, company)
VALUES ('gitlab',
        700100,
        500,
        0,
        current_timestamp,
        'kotlin-group',
        'organization',
        'kotlin-group',
        null, null, null, null, null, null);

-- GitLab repository for the test
INSERT INTO public.scm_repo (provider, id_native, id, owner_id, has_gh_pages, has_issues, has_wiki, has_readme,
                             created_ts, updated_at, last_activity_ts, stars, open_issues, name, description, homepage,
                             license_key, license_name, default_branch)
VALUES ('gitlab',
        700200,
        900,
        500,
        false,
        true,
        true,
        true,
        '2023-02-08 01:28:54.000000',
        current_timestamp - interval '24 hours',
        '2023-02-19 17:44:36.000000',
        0,
        0,
        'kmp-lib',
        null,
        null,
        'mit',
        'MIT License',
        'main');

INSERT INTO public.project (id, scm_repo_id, latest_version_ts, latest_version, description, name, minimized_readme, owner_id)
VALUES (20001,
        900,
        current_timestamp,
        '1.0.0',
        'Initial description',
        'kmp-lib',
        'initial minimized readme',
        500);

INSERT INTO public.readme_metadata (id, scm_repo_id, last_synced_at, last_processed_at)
VALUES (20001, 900, current_timestamp - interval '24 hours', current_timestamp - interval '24 hours');
