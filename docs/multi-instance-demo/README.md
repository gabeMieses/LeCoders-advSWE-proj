# Multiple client instances: demo and evidence (issue #40)

The service must support several instances of the client program running at the same time
on different machines. This folder holds the steps for that demo and the evidence from each
run. How the service tells instances apart is explained in the main README, in
[Multiple client instances](../../README.md#multiple-client-instances).

## The two-machine run (cloud)

Two client instances run at the same time on two different machines against the cloud
deployment: a laptop and [Google Cloud Shell](https://cloud.google.com/shell), a Linux VM in
Google's data center with its own network address. A teammate's laptop works the same way as
Cloud Shell. Each machine needs Java 17+ and the client jar.

**Machine 1, the laptop** (from the repository root):

```bash
cd client && mvn -q package -DskipTests
script -q ../docs/multi-instance-demo/cloud-run-<date>-laptop.txt   # records the session
export POLL_SERVICE_URL=https://poll-service-478099073947.us-east1.run.app
alias poll-client="java -jar $PWD/target/poll-client.jar"
```

**Machine 2, Cloud Shell** (the `>_` button in the Google Cloud console):

```bash
git clone https://github.com/gabeMieses/LeCoders-advSWE-proj.git
cd LeCoders-advSWE-proj/client && mvn -q package -DskipTests
script -q ~/cloud-run-<date>-cloudshell.txt                        # records the session
export POLL_SERVICE_URL=https://poll-service-478099073947.us-east1.run.app
alias poll-client="java -jar $PWD/target/poll-client.jar"
```

`script` starts a new shell, so set the URL and the alias after it, as above.

Each machine uses the default instance, so there is no `--instance` option: the machines are
told apart only by the key each one gets in step 1.

| # | Machine | Command | Expected |
|---|---|---|---|
| 1 | Both | `poll-client register` | Each gets a different client id |
| 2 | Laptop | `poll-client create "Where should the team offsite be?" Beach Mountains City Lake` | `Created poll <P>` |
| 3 | Cloud Shell | `poll-client show <P>` | The same question and options, and `Another instance created this poll` |
| 4 | Both, **at the same time** | Laptop: `poll-client simulate <P> 200 --seed 11 --voter-prefix laptop-`; Cloud Shell: `poll-client simulate <P> 200 --seed 22 --voter-prefix shell-` | Each prints `200 accepted, 0 rejected` |
| 5 | Cloud Shell | `poll-client vote <P> laptop-1 0` | `Error 400: voter laptop-1 has already voted on this poll` (a voter the laptop submitted) |
| 6 | Both | `poll-client compare <P>` | Both show `400 ballot(s)` and identical tables |
| 7 | Cloud Shell | `poll-client delete <P>` | `Error 401: only the client program that created the poll may delete it` |
| 8 | Laptop | `poll-client delete <P>` | `Deleted poll <P> and its 400 ballot(s).` |
| 9 | Cloud Shell | `poll-client show <P>` | `Error 404: unknown poll_id <P>` |

**Evidence.** Type `exit` on both machines to stop recording. Download the Cloud Shell file
(run `cloudshell download ~/cloud-run-<date>-cloudshell.txt`, or **⋮ → Download**) into this folder. Take a
screenshot of step 6 on each machine, `cloud-run-<date>-laptop.png` and
`cloud-run-<date>-cloudshell.png`. Then add a row to the log below.

## Rehearsal script

[`local-rehearsal.sh`](local-rehearsal.sh) runs the same steps from one machine with three
instances, each with its own key folder, and casts their 600 ballots in parallel. Run it from
the repository root with the client built:

```bash
docs/multi-instance-demo/local-rehearsal.sh                  # local service
POLL_SERVICE_URL=https://poll-service-478099073947.us-east1.run.app \
    docs/multi-instance-demo/local-rehearsal.sh              # cloud service
```

It doesn't replace the two-machine run, but it tests the same behaviour, with more instances
and more simultaneous ballots, and can be run any time.

## Run log

| Date (UTC) | Run | Service | Machines / tester | Result | Evidence |
|---|---|---|---|---|---|
| 2026-12-08 | Rehearsal, 3 instances on one machine | Local, `mvn spring-boot:run` (H2), main at `d747b65` | One laptop, Jason Dixon | All steps as expected. 600 ballots cast in parallel, all accepted; all three instances saw identical results; the two non-owners were refused delete (401), the owner deleted | [`local-rehearsal-output.txt`](local-rehearsal-output.txt) |
| 2026-12-08 | Rehearsal, 3 instances on one machine | Cloud Run + Cloud SQL, main at `223d5b2` | One laptop, Jason Dixon | Same as above, against the deployed service | [`cloud-rehearsal-2026-12-08.txt`](cloud-rehearsal-2026-12-08.txt) |
| 2026-12-08, 03:13 to 03:24 | **Two machines: a MacBook Air and Google Cloud Shell** | Cloud Run + Cloud SQL, main at `223d5b2` | Jason Dixon | All 9 steps as expected. The machines registered as clients 12 and 13. Cloud Shell read poll 26, which the laptop created, and both cast 200 ballots at the same time, all accepted. Cloud Shell couldn't reuse the laptop's voter `laptop-1` (400). Both saw 400 ballots and identical results (plurality and ranked choice: City; Borda: Beach). Cloud Shell was refused delete (401), the laptop deleted the poll with its 400 ballots, and Cloud Shell then got 404. Each machine also has one rejected `simulate P` line from typing the placeholder instead of the id; the client refused it locally and sent nothing | Transcripts: [laptop](cloud-run-2026-12-08-laptop.txt), [Cloud Shell](cloud-run-2026-12-08-cloudshell.txt) ([unedited recording](cloud-run-2026-12-08-cloudshell-raw.txt)); screenshots: [laptop](cloud-run-2026-12-08-laptop.png), [Cloud Shell](cloud-run-2026-12-08-cloudshell.png) |

The Cloud Shell transcript has had terminal control codes and Cloud Shell's doubled command
echo removed so it reads like the laptop's; the `-raw` file is the recording exactly as
`script` saved it.
