<?php
/** Part of the test server: stands in for the YouTube feed of one channel, with two past videos. */
class Test_Feed extends Plugin {
	private const CHANNEL = 'UCtestchannel00000000000';

	function about() {
		return [1.0, 'A YouTube channel for tests', 'P6g9YHK6', true];
	}

	function api_version() {
		return 2;
	}

	function init($host) {
		$host->add_hook($host::HOOK_SUBSCRIBE_FEED, $this);
		$host->add_hook($host::HOOK_FEED_BASIC_INFO, $this);
		$host->add_hook($host::HOOK_FETCH_FEED, $this);
	}

	function hook_subscribe_feed($contents, $url, $auth_login, $auth_pass) {
		return $this->feed($url) ?? $contents;
	}

	function hook_feed_basic_info($basic_info, $fetch_url, $owner_uid, $feed_id, $auth_login, $auth_pass) {
		return $this->feed($fetch_url) ? ['title' => 'New channel', 'site_url' => 'https://www.youtube.com/'] : $basic_info;
	}

	function hook_fetch_feed($feed_data, $fetch_url, $owner_uid, $feed, $last_article_timestamp, $auth_login, $auth_pass) {
		return $this->feed($fetch_url) ?? $feed_data;
	}

	private function feed(string $url): ?string {
		if (!str_contains($url, self::CHANNEL)) {
			return null;
		}
		$entries = '';
		foreach (['bbbbbbbbbb1' => '2020-01-01T10:00:00+00:00', 'bbbbbbbbbb2' => '2026-01-01T10:00:00+00:00'] as $id => $date) {
			$entries .= "<entry><id>yt:video:$id</id><title>Past $id</title><published>$date</published><updated>$date</updated>"
				. "<link rel=\"alternate\" href=\"https://www.youtube.com/watch?v=$id\"/><author><name>New channel</name></author></entry>";
		}
		return '<?xml version="1.0" encoding="UTF-8"?><feed xmlns="http://www.w3.org/2005/Atom"><title>New channel</title>'
			. "<id>yt:channel</id><updated>2026-01-01T10:00:00+00:00</updated>$entries</feed>";
	}
}
