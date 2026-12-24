"""Read-only independent control-plane witness candidate; #65 / #92.

Never discovers/enrolls expected identity. Registry comes from independent review.
This script cannot sign or activate the CLI. An external trusted authority must
sign the exact emitted bytes; no private key belongs to the JDBC operator.
"""
import argparse, datetime, json, os, re, subprocess
from pathlib import Path

DIGEST='postgres@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328'
FIELDS={'jdbcTarget','database','systemIdentifier','serverVersion','recovery','project','containerId','volumeName','volumeCreatedAt','networkId','imageId','imageDigest'}

def strict_object(pairs):
    obj={}
    for key,value in pairs:
        if key in obj:raise ValueError('Duplicate registry property')
        obj[key]=value
    return obj

def inspect(kind,identifier):
    try:value=json.loads(subprocess.check_output(['docker',kind,'inspect',identifier],text=True,stderr=subprocess.PIPE))
    except (subprocess.CalledProcessError,OSError,json.JSONDecodeError) as error:raise ValueError('Independent Docker resource unavailable') from error
    if not isinstance(value,list) or len(value)!=1:raise ValueError('Ambiguous Docker observation')
    return value[0]

def postgres_tuple(container,database,user):
    sql="SELECT json_build_object('database',current_database(),'systemIdentifier',system_identifier::text,'serverVersion',current_setting('server_version_num')::int,'recovery',pg_is_in_recovery())::text FROM pg_control_system()"
    raw=subprocess.check_output(['docker','exec',container,'psql','--no-psqlrc','--username',user,'--dbname',database,'--no-password','--tuples-only','--no-align','--set','ON_ERROR_STOP=1','--command',sql],text=True)
    return json.loads(raw,object_pairs_hook=strict_object)

def observe(expected,nonce,container_id,read=inspect,read_database=None,now=None):
    if set(expected)!=FIELDS or not re.fullmatch('[0-9a-f]{32}',nonce):raise ValueError('Incomplete reviewed identity/challenge')
    for key in FIELDS-{'serverVersion','recovery'}:
        if not isinstance(expected[key],str) or not expected[key]:raise ValueError('Missing reviewed identity')
    if expected['imageDigest']!=DIGEST or expected['serverVersion']!=180007 or expected['recovery'] is not False:raise ValueError('Wrong reviewed PostgreSQL identity')
    for key in ['containerId','networkId']:
        if not re.fullmatch('[0-9a-f]{64}',expected[key]):raise ValueError('Noncanonical resource ID')
    if not re.fullmatch('[0-9a-f]{64}',container_id):raise ValueError('Independent target handle required')
    container=read('container',container_id)
    if container['Id']!=expected['containerId'] or container['Image']!=expected['imageId']:raise ValueError('Wrong container/image')
    volume=read('volume',expected['volumeName']);network=read('network',expected['networkId']);image=read('image',expected['imageId'])
    if not container['State']['Running'] or container['State'].get('Health',{}).get('Status')!='healthy':raise ValueError('Unhealthy target')
    labels=container['Config'].get('Labels') or {}
    if labels.get('com.docker.compose.project')!=expected['project'] or labels.get('com.docker.compose.service')!='postgres':raise ValueError('Wrong Compose scope')
    if container['HostConfig'].get('PortBindings') or any(container['NetworkSettings'].get('Ports',{}).values()):raise ValueError('Published PostgreSQL port denied')
    networks=container['NetworkSettings']['Networks']
    if len(networks)!=1 or next(iter(networks.values()))['NetworkID']!=expected['networkId']:raise ValueError('Wrong network attachment')
    mounts=container['Mounts']
    if len(mounts)!=1 or mounts[0].get('Type')!='volume' or mounts[0].get('Name')!=expected['volumeName'] or mounts[0].get('Destination')!='/var/lib/postgresql':raise ValueError('Wrong data volume')
    if volume['Name']!=expected['volumeName'] or volume['CreatedAt']!=expected['volumeCreatedAt'] or volume.get('Driver')!='local' or (volume.get('Labels') or {}).get('com.docker.compose.project')!=expected['project']:raise ValueError('Wrong/copied volume')
    if network['Id']!=expected['networkId'] or (network.get('Labels') or {}).get('com.docker.compose.project')!=expected['project'] or expected['containerId'] not in network.get('Containers',{}):raise ValueError('Wrong Compose network')
    if image['Id']!=expected['imageId'] or DIGEST not in image.get('RepoDigests',[]):raise ValueError('Wrong pinned image')
    if read_database is None:raise ValueError('Independent database observation required')
    actual_database=read_database(container_id,expected['database'])
    if actual_database!={key:expected[key] for key in ['database','systemIdentifier','serverVersion','recovery']}:raise ValueError('Database/resource tuple mismatch')
    now=now or datetime.datetime.now(datetime.timezone.utc)
    stamp=lambda value:value.isoformat(timespec='seconds').replace('+00:00','Z')
    return {'schemaVersion':1,'nonce':nonce,'issuedAt':stamp(now),'expiresAt':stamp(now+datetime.timedelta(seconds=60)),**expected,'postgresPublished':False,'mountDestination':'/var/lib/postgresql'}

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--registry',type=Path,required=True);p.add_argument('--nonce',required=True);p.add_argument('--container-id',required=True);p.add_argument('--inspector-user',required=True);p.add_argument('--out',type=Path,required=True);args=p.parse_args()
    expected=json.loads(args.registry.read_text(encoding='utf8'),object_pairs_hook=strict_object)
    payload=observe(expected,args.nonce,args.container_id,read_database=lambda container,database:postgres_tuple(container,database,args.inspector_user))
    raw=(json.dumps(payload,sort_keys=True,separators=(',',':'))+'\n').encode()
    fd=os.open(args.out,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
    with os.fdopen(fd,'wb') as stream:stream.write(raw)
    print('Unsigned independent witness prepared; external signing and review required. CLI remains closed.')
if __name__=='__main__':main()
