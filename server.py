# Optional Local PC Backend for JARVIS PWA
# Run: pip install flask flask-cors
# Start: python server.py
from flask import Flask, request, jsonify
from flask_cors import CORS
import os
import subprocess
import datetime

app = Flask(__name__)
CORS(app)

@app.route('/command', methods=['POST'])
def handle_command():
    data = request.get_json(silent=True) or {}
    cmd = (data.get('command') or '').lower().strip()

    if 'notepad' in cmd:
        subprocess.Popen(['notepad.exe'])
        return jsonify({'reply': 'Opening Notepad on your PC.'})
    if 'calculator' in cmd or 'calc' in cmd:
        subprocess.Popen(['calc.exe'])
        return jsonify({'reply': 'Opening Calculator on your PC.'})
    if 'explorer' in cmd or 'files' in cmd:
        subprocess.Popen(['explorer.exe'])
        return jsonify({'reply': 'Opening File Explorer.'})
    if 'time' in cmd:
        return jsonify({'reply': f'PC time is {datetime.datetime.now().strftime("%I:%M %p")}.'})

    return jsonify({'reply': f'Local PC server received: {cmd}'})

if __name__ == '__main__':
    app.run(host='127.0.0.1', port=5000)
