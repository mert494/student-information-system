"""Strict LOCAL review inventory, independent of Baris's hosted #100 scope."""
import argparse,hashlib,json
from pathlib import Path
from run_postgres_ci import verify_reports

def verify(root,reports,started):
    contract=json.loads((root/'scripts/s404_v7_review_inventory.json').read_text())
    if contract['scope']!='LOCAL_OPT_IN_REVIEW_ONLY_NOT_HOSTED_OR_ACTIVATION_ACCEPTANCE' or contract['cliEnabled'] is not False or contract['lockPlan']!='ARDA_FINAL_TWELVE_SRX' or contract['deploymentAcceptance'] is not False:raise ValueError('Review/activation boundary missing')
    actual=sorted(p.name for p in (root/'backend/src/main/resources/db/migration').glob('*.sql'))
    if actual!=sorted(contract['migrations']):raise ValueError('Unexpected migration inventory')
    resource=root/'backend/src/main/resources/demo-admin/security-metadata-v2.txt'
    if hashlib.sha256(resource.read_bytes()).hexdigest()!=contract['securityCandidateSha256']:raise ValueError('Unexpected source security fingerprint')
    if sum(contract['classes'].values())!=contract['expected']:raise ValueError('Explicit case count mismatch')
    return verify_reports(reports,contract['classes'],started,contract.get('testcases'))

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--reports',type=Path,required=True);p.add_argument('--started-at',type=float,required=True);a=p.parse_args()
    result=verify(Path(__file__).resolve().parents[1],a.reports,a.started_at)
    print(json.dumps({'scope':'LOCAL_REVIEW_ONLY','status':'PASS','counts':result,'cliEnabled':False}))
if __name__=='__main__':main()
