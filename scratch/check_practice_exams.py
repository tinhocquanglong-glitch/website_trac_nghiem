import sys
import paramiko

sys.stdout.reconfigure(encoding='utf-8')

client = paramiko.SSHClient()
client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
client.connect('103.57.221.164', port=24700, username='root', password='k8!-ekkp5+hWOqTR+xfv', timeout=15)

cmd = "mysql -u root -p'WebTn@2026!Secure' web_tn_v1 -e 'SELECT id, id_name, name_exam, is_practice, is_public, grade_level, target_grade, subject_id, lesson_id, lesson_plan_lesson_id FROM exam WHERE is_practice = 1;'"
stdin, stdout, stderr = client.exec_command(cmd)
print('PRACTICE EXAMS:\n', stdout.read().decode('utf-8', errors='ignore'))

cmd2 = "mysql -u root -p'WebTn@2026!Secure' web_tn_v1 -e 'SELECT id, id_name, name_exam, is_practice, is_public, grade_level, target_grade, subject_id, lesson_id, lesson_plan_lesson_id FROM exam;'"
stdin, stdout, stderr = client.exec_command(cmd2)
print('ALL EXAMS:\n', stdout.read().decode('utf-8', errors='ignore'))

client.close()
