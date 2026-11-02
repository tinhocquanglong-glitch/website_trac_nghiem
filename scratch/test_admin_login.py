import sys
import paramiko

sys.stdout.reconfigure(encoding='utf-8')

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

cmd = "curl -s -i -c /tmp/admin_cookie.txt -d 'username=admin&password=Demo@123456' http://127.0.0.1:8095/login"
stdin, stdout, stderr = client.exec_command(cmd)
print(stdout.read().decode('utf-8', errors='ignore'))
client.close()
