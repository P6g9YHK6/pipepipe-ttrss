#!/usr/bin/env python3
"""https with basic auth in front of the test server, as in a real setup. For the device test.

    https-proxy.py <certificate> <key>        PROXY_AUTH=none leaves out the basic auth

Listens on 127.0.0.1:8443, which is 10.0.2.2:8443 for an emulator.
"""
import base64
import http.client
import http.server
import json
import os
import ssl
import sys

EXPECTED = 'Basic ' + base64.b64encode('gate:kéy'.encode()).decode()


class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'

    def do_POST(self):
        body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
        if os.environ.get('PROXY_AUTH') != 'none' and self.headers.get('Authorization') != EXPECTED:
            print('401', flush=True)
            self.answer(401, b'')
            return
        server = http.client.HTTPConnection('127.0.0.1', 8480, timeout=60)
        server.request('POST', self.path, body, {'Content-Type': self.headers.get('Content-Type', '')})
        response = server.getresponse()
        print(response.status, json.loads(body).get('op'), flush=True)
        self.answer(response.status, response.read())

    def answer(self, status, body):
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
context.load_cert_chain(sys.argv[1], sys.argv[2])
server = http.server.ThreadingHTTPServer(('127.0.0.1', 8443), Handler)
server.socket = context.wrap_socket(server.socket, server_side=True)
server.serve_forever()
