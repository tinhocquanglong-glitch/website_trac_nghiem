import paramiko

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

stdin, stdout, stderr = client.exec_command("systemctl list-units --type=service | grep -i web")
print('SERVICES:\n', stdout.read().decode('utf-8', errors='ignore'))

client.close()
