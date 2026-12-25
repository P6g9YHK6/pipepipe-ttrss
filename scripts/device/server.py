#!/usr/bin/env python3
"""Looks at and changes articles on the test server. For the device test.

    server.py unread              titles of the unread videos, one per line
    server.py set-unread <title>  sets an article back to unread
    server.py unsubscribe <title> removes a feed
    server.py videos <title>      number of videos of a feed: all, unread; nothing without the feed
"""
import json
import sys
import urllib.request


def call(op, **request):
    request = urllib.request.Request('http://127.0.0.1:8480/api/', json.dumps({'op': op, **request}).encode(),
                                     {'Content-Type': 'application/json'})
    answer = json.load(urllib.request.urlopen(request, timeout=30))
    if answer['status'] != 0:
        sys.exit(f'{op}: {answer["content"]}')
    return answer['content']


sid = call('login', user='admin', password='test-pass')['session_id']
if sys.argv[1] == 'unread':
    articles = call('getHeadlines', sid=sid, feed_id=-4, view_mode='unread', limit=200)
    print('\n'.join(sorted(a['title'] for a in articles if 'youtube.com' in a['link'])))
elif sys.argv[1] == 'unsubscribe':
    for feed in call('getFeeds', sid=sid, cat_id=-3):
        if feed['title'] == sys.argv[2]:
            call('unsubscribeFeed', sid=sid, feed_id=feed['id'])
elif sys.argv[1] == 'videos':
    for feed in call('getFeeds', sid=sid, cat_id=-3):
        if feed['title'] == sys.argv[2]:
            articles = call('getHeadlines', sid=sid, feed_id=feed['id'], view_mode='all_articles', limit=200)
            print(f"{len(articles)}, {sum(a['unread'] for a in articles)}")
else:
    articles = call('getHeadlines', sid=sid, feed_id=-4, view_mode='all_articles', limit=200)
    ids = [str(a['id']) for a in articles if a['title'] == sys.argv[2]]
    call('updateArticle', sid=sid, article_ids=','.join(ids), mode=1, field=2)
