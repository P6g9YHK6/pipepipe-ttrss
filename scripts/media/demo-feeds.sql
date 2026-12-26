-- What the pictures and the demo show: Blender's open films (CC BY), space agencies and science.
-- More than 20 channels, as pictures and subscriber counts are asked for ten at a time.
create temp table feed (n int, category text, title text, channel text);
insert into feed values
    (1, 'Films', 'Blender Studio', 'UCz75RVbH8q2jdBJ4SnwuZZQ'),
    (2, 'Films', 'Blender', 'UCSMOQeBJ2RAnuFungnQOxLg'),
    (3, 'Space', 'NASA Goddard', 'UCAY-SMFNfynqz1bdoaV8BeQ'),
    (4, 'Space', 'NASA', 'UCLA_DiR1FfKNvjuUpBHmylQ'),
    (5, 'Space', 'European Space Agency, ESA', 'UCIBaDdAbGlFDeS33shmlD0A'),
    (6, 'Space', 'NASA JPL', 'UCryGec9PdUCLjpJW2mgCuLw'),
    (7, 'Space', 'NASA Kennedy', 'UCjJtr2fFcUp6yljzJOzpHUg'),
    (8, 'Space', 'NASA Marshall', 'UCYKfAzPEXMQsGtNfBCNa_BA'),
    (9, 'Space', 'NASA Glenn', 'UCjwomG9UlE6H0xqpJcmAsQw'),
    (10, 'Space', 'NASA Langley', 'UCSv7zzf9wjmqMnk6zzN5gYQ'),
    (11, 'Space', 'NASA Ames', 'UCggQcRNVNRaH3uEb4nqf0zg'),
    (12, 'Space', 'NASA Armstrong', 'UCLsYrDS9jYL_dO1g8qe2ctw'),
    (13, 'Space', 'NASA Stennis', 'UCcMaUeefGqJLtVJxmc81GIQ'),
    (14, 'Space', 'Canadian Space Agency', 'UCdNtqpHlU1pCaVy2wlzxHKQ'),
    (15, 'Space', 'DLR', 'UC2iaRtEaE3Xbj3wPBot1-ZQ'),
    (16, 'Space', 'Hubble and Webb, ESA', 'UCllDaJE5yvO0PbjqvIn3iCw'),
    (17, 'Space', 'ISRO', 'UCw5hEVOTfz_AfzsNFWyNlNg'),
    (18, 'Science', 'European Southern Observatory', 'UCIhYoC2VIAJqCkoIWNHBQ3Q'),
    (19, 'Science', 'CERN', 'UCrHXK2A9JtiexqwHuWGeSMg'),
    (20, 'Science', 'NOAA', 'UCe9IxQeBttZIYl5c43ycf9g'),
    (21, 'Science', 'USGS', 'UCeXH8GZyV3sVqAr45AvupOA');
insert into ttrss_feed_categories (owner_uid, title)
    select distinct u.id, f.category from feed f, ttrss_users u where u.login = 'admin';
insert into ttrss_feeds (owner_uid, title, feed_url, cat_id, last_updated)
    select c.owner_uid, f.title, 'https://www.youtube.com/feeds/videos.xml?channel_id=' || f.channel, c.id, now()
    from feed f join ttrss_feed_categories c on c.title = f.category order by f.n;

create temp table article (n int, feed int, title text, video text, unread boolean);
insert into article values
    (1, 1, 'Spring', 'WhWc3b3KhnY', true),
    (2, 3, 'Roman First Images: Carina Nebula Complex', 'AZxEJipSV1A', true),
    (3, 2, 'Sintel', 'eRsGyueVLvQ', true),
    (4, 3, 'Tour of the Moon in 4K', 'nr5Pj6GQL2o', true),
    (5, 1, 'Sprite Fright', '_cMxraX_5RE', true),
    (6, 5, 'Explore Aram Chaos on Mars', 'Q4gZugJKY0o', true),
    (7, 2, 'Big Buck Bunny', 'aqz-KE-bpKQ', true),
    (8, 3, 'Roman First Images: Orion Nebula', 'aYxpuFz5bWs', true),
    (9, 1, 'Coffee Run', 'PVGeM40dABA', false),
    (10, 1, 'CHARGE', 'UXqq0ZvbOnk', false),
    (11, 1, 'WING IT!', 'u9lj-c29dxI', false),
    (12, 1, 'Agent 327: Operation Barbershop', 'mN0zPOpADL4', false);
insert into ttrss_entries (title, guid, link, updated, content, content_hash, date_entered, date_updated, author)
    select a.title, 'demo:' || a.n, 'https://www.youtube.com/watch?v=' || a.video, now() - a.n * interval '1 day', '', '',
        now(), now(), f.title
    from article a join feed f on f.n = a.feed;
insert into ttrss_user_entries (ref_id, uuid, feed_id, owner_uid, tag_cache, label_cache, unread)
    select e.id, '', t.id, t.owner_uid, '', '', a.unread
    from article a
    join ttrss_entries e on e.guid = 'demo:' || a.n
    join feed f on f.n = a.feed
    join ttrss_feeds t on t.title = f.title;
