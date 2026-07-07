-- A GitLab nested-group owner: its login is the full namespace path (contains a slash).
INSERT INTO public.scm_owner (provider, id_native, id, followers, updated_at, login, type, name, description,
                              homepage, twitter_handle, email, location, company)
VALUES ('gitlab', 830100, 700, 0, current_timestamp, 'opensavvy/groundwork', 'organization', 'groundwork',
        null, null, null, null, null, null);
