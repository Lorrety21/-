import csv, subprocess, hashlib, concurrent.futures, pathlib
def verify(row):
    path=pathlib.Path('audio/%03d.mp3'%int(row[0]))
    assert hashlib.sha256(path.read_bytes()).hexdigest()==row[-1]
    result=subprocess.check_output(['ffmpeg','-nostdin','-v','error','-xerror','-i',str(path),'-map','0:a:0','-progress','pipe:1','-f','null','-']).decode()
    duration=float(result.split('out_time_us=')[-1].splitlines()[0])/1000000
    assert duration>60 and abs(duration-int(row[4]))<2,(path,duration)
    return duration
rows=list(csv.reader(open('docs/music.tsv',encoding='utf-8-sig'),delimiter='\t'))[1:]
assert len(set(r[-1] for r in rows))==len(rows)==100
with concurrent.futures.ThreadPoolExecutor(4) as pool:
    times=list(pool.map(verify,rows))
print(len(times), min(times),max(times),sum(times))
