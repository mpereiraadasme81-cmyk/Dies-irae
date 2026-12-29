import socket,struct,sys
class R:
    def __init__(s,p=25575):
        s.s=socket.create_connection(('127.0.0.1',p)); s.s.settimeout(120); s.x(3,'lab')
    def x(s,t,b):
        b=b.encode(); s.s.sendall(struct.pack('<iii',len(b)+10,7,t)+b+b'\0\0')
        n=struct.unpack('<i',s.r(4))[0]; return s.r(n)[8:-2].decode('utf8','replace')
    def r(s,n):
        o=b''
        while len(o)<n: o+=s.s.recv(n-len(o))
        return o
    def c(s,b): return s.x(2,b)
if __name__=='__main__':
    r=R()
    for l in (sys.argv[1:] or sys.stdin.read().splitlines()):
        if l.strip(): print('>',l[:110]); print('  ',r.c(l)[:600])
