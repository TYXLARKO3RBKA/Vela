import http.server,threading,socket
class Handler(http.server.BaseHTTPRequestHandler):
 def do_GET(self):
    self.send_response(204)
    self.end_headers()
server=http.server.HTTPServer(('127.0.0.1',19528),Handler)
threading.Thread(target=server.serve_forever,daemon=True).start()
s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM)
s.bind(('127.0.0.1',19528))
while True:
 data,addr=s.recvfrom(1024)
 print(data,flush=True)
 s.sendto(b"OK-"+data,addr)
