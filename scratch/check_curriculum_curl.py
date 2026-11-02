import paramiko

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=30)
stdin, stdout, stderr = client.exec_command("curl -k -s -I https://127.0.0.1/curriculum -H 'Host: schoolmanagement.edu.vn'")
print(stdout.read().decode('utf-8', errors='ignore'))
client.close()
