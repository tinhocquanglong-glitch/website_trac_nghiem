import sys
import time
import paramiko

sys.stdout.reconfigure(encoding='utf-8')

host = '103.57.221.164'
port = 24700
user = 'root'
pw = 'k8!-ekkp5+hWOqTR+xfv'

local_jar = 'target/WebThiTracNghiem-0.0.1-SNAPSHOT.jar'
remote_new_jar = '/var/www/webthitracnghiem/app.jar.new'
remote_jar = '/var/www/webthitracnghiem/app.jar'

print("Connecting to VPS via SSH & SFTP...")
client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect(host, port=port, username=user, password=pw, timeout=30)

sftp = client.open_sftp()
print(f"Uploading {local_jar} to {remote_new_jar}...")
sftp.put(local_jar, remote_new_jar)
sftp.close()
print("Upload complete!")

print("Stopping webthitracnghiem.service and replacing jar...")
cmd_replace = f"systemctl stop webthitracnghiem && mv {remote_new_jar} {remote_jar} && systemctl start webthitracnghiem"
stdin, stdout, stderr = client.exec_command(cmd_replace)
stdout.channel.recv_exit_status()
print("Service restarted.")

print("Updating database: setting class_id = 10 for questions 55-74 if NULL...")
cmd_db = 'mysql -u root -p"WebTn@2026!Secure" web_tn_v1 -e "UPDATE question SET class_id = 10 WHERE ques_id BETWEEN 55 AND 74 AND class_id IS NULL; SELECT ques_id, title, subject_id, class_id FROM question WHERE ques_id BETWEEN 55 AND 60;"'
stdin, stdout, stderr = client.exec_command(cmd_db)
print("DB UPDATE:\n", stdout.read().decode('utf-8', errors='ignore'))

print("Waiting 10 seconds for Spring Boot to start...")
time.sleep(10)

stdin, stdout, stderr = client.exec_command("systemctl status webthitracnghiem --no-pager | head -n 15")
print("STATUS:\n", stdout.read().decode('utf-8', errors='ignore'))

client.close()
