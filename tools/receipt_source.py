"""Require an existing receipt only if a previous run reached submission."""
import json
import os
import subprocess


def source(store, run, resume, jobs):
    if resume and not resume.isdecimal():
        raise ValueError('Expected a numeric Actions run ID')
    for job in jobs:
        for step in job['steps']:
            if step['name'] == f'Verify and submit {store}' and step['conclusion'] != 'skipped':
                return run
    return resume


if __name__ == '__main__':
    run = os.environ['GITHUB_RUN_ID']
    repo = os.environ['GITHUB_REPOSITORY']
    jobs = []
    for attempt in range(1, int(os.environ['GITHUB_RUN_ATTEMPT'])):
        url = f'repos/{repo}/actions/runs/{run}/attempts/{attempt}/jobs?per_page=100'
        pages = json.loads(subprocess.check_output(['gh', 'api', '--paginate', '--slurp', url]))
        jobs.extend(job for page in pages for job in page['jobs'])
    print('run=' + source(os.environ['STORE'], run, os.environ['RESUME'], jobs))
