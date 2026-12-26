-- What the pictures and the demo show: Blender's open films (CC BY) and space agencies.
create temp table feed (n int, category text, title text, channel text);
insert into feed values
    (1, 'Films', 'Blender Studio', 'UCz75RVbH8q2jdBJ4SnwuZZQ'),
    (2, 'Films', 'Blender', 'UCSMOQeBJ2RAnuFungnQOxLg'),
    (3, 'Space', 'NASA Goddard', 'UCAY-SMFNfynqz1bdoaV8BeQ'),
    (4, 'Space', 'NASA', 'UCLA_DiR1FfKNvjuUpBHmylQ'),
    (5, 'Space', 'European Space Agency, ESA', 'UCIBaDdAbGlFDeS33shmlD0A'),
    (6, 'Space', 'NASA JPL', 'UCryGec9PdUCLjpJW2mgCuLw');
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
