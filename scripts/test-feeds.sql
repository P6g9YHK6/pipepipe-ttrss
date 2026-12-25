-- Two YouTube channels and a blog. Four unread videos in all, one of them a Short; one video is read.
create temp table feed (n int, title text, url text);
insert into feed values
    (1, 'Test channel', 'https://www.youtube.com/feeds/videos.xml?channel_id=UC4QobU6STFB0P71PMvOGN5A'),
    (2, 'Canal numéro deux', 'https://www.youtube.com/feeds/videos.xml?channel_id=UCBJycsmduvYEL83R_U4JriQ'),
    (3, 'A blog', 'https://example.org/feed.xml');
insert into ttrss_feeds (owner_uid, title, feed_url, last_updated)
    select u.id, f.title, f.url, now() from feed f, ttrss_users u where u.login = 'admin' order by f.n;

insert into ttrss_feed_categories (owner_uid, title) select id, 'L''été' from ttrss_users where login = 'admin';
insert into ttrss_feed_categories (owner_uid, title) select id, 'Only a blog' from ttrss_users where login = 'admin';
update ttrss_feeds set cat_id = (select id from ttrss_feed_categories where title = 'L''été') where title = 'Canal numéro deux';
update ttrss_feeds set cat_id = (select id from ttrss_feed_categories where title = 'Only a blog') where title = 'A blog';

create temp table article (n int, feed int, title text, link text, unread boolean);
insert into article values
    (1, 1, 'Me at the zoo', 'https://www.youtube.com/watch?v=jNQXAC9IVRw', true),
    (2, 1, 'Already seen', 'https://www.youtube.com/watch?v=aaaaaaaaaa1', false),
    (3, 1, 'A Short', 'https://www.youtube.com/shorts/aaaaaaaaaa2', true),
    (4, 2, 'Été & <hiver>', 'https://www.youtube.com/watch?v=aaaaaaaaaa3', true),
    (5, 2, 'Second video', 'https://www.youtube.com/watch?v=aaaaaaaaaa4', true),
    (6, 3, 'Blog post', 'https://example.org/post', true);
insert into ttrss_entries (title, guid, link, updated, content, content_hash, date_entered, date_updated, author)
    select title, 'test:' || n, link, now() - n * interval '1 day', '', '', now(), now(), 'Author ' || feed from article;
insert into ttrss_user_entries (ref_id, uuid, feed_id, owner_uid, tag_cache, label_cache, unread)
    select e.id, '', f.id, f.owner_uid, '', '', a.unread
    from article a
    join ttrss_entries e on e.guid = 'test:' || a.n
    join feed t on t.n = a.feed
    join ttrss_feeds f on f.feed_url = t.url;
