import sys
import paramiko

sys.stdout.reconfigure(encoding='utf-8')

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

cmd = "mysql -u root -p'WebTn@2026!Secure' web_tn_v1 -e 'SELECT ur.username, r.role_name FROM user_role ur JOIN role r ON ur.role_id = r.id WHERE ur.username = \"gv_toan\";'"
stdin, stdout, stderr = client.exec_command(cmd)
print(stdout.read().decode('utf-8', errors='ignore'))
client.close()
