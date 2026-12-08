# Multiple client instances: demo and evidence (issue #40)

The service must support several instances of the client program running at the same time
on different machines. This folder holds the steps for that demo and the evidence from each
run. How the service tells instances apart is explained in the main README, in
[Multiple client instances](../../README.md#multiple-client-instances).

## The three-laptop run (cloud)

Three teammates, each on their own laptop, run the client against the cloud deployment at
the same time. Each laptop needs Java 17+ and the client jar (`cd client && mvn package`), and:

```bash
export POLL_SERVICE_URL=<Cloud Run URL from the main README>
alias poll-client="java -jar $(pwd)/target/poll-client.jar"
```

Each laptop uses the default instance, so there is no `--instance` option: the laptops are
told apart by the key each one gets in step 1.

| # | Laptop | Command | Expected |
|---|---|---|---|
| 1 | A, B and C | `poll-client register --name "Election Simulator"` | Each gets a different client id; `whoami` shows it |
| 2 | A | `poll-client create "Where should the team offsite be?" Beach Mountains City Lake` | `Created poll <P>`. **A posts `<P>` in the team chat** |
| 3 | B and C | `poll-client show <P>` | The same question and options, and `Another instance created this poll` |
| 4 | A, B and C, **at the same time** (count down in the call) | A: `poll-client simulate <P> 200 --seed 11 --voter-prefix a-`; B: the same with `--seed 22 --voter-prefix b-`; C: `--seed 33 --voter-prefix c-` | Each prints `200 accepted, 0 rejected` |
| 5 | C | `poll-client vote <P> a-1 0` | `Error 400: voter a-1 has already voted on this poll` (a voter A submitted) |
| 6 | A, B and C | `poll-client compare <P>` | All three show `600 ballot(s)` and identical tables |
| 7 | B, then C | `poll-client delete <P>` | `Error 401: only the client program that created the poll may delete it` |
| 8 | A | `poll-client delete <P>` | `Deleted poll <P> and its 600 ballot(s).` |
| 9 | C | `poll-client show <P>` | `Error 404: unknown poll_id <P>` |

**Evidence.** Each laptop saves its terminal output as `cloud-run-<date>-laptop-<a|b|c>.txt`
in this folder (copy from the terminal, or run each command with `2>&1 | tee -a <file>`),
and takes one screenshot of step 6, `cloud-run-<date>-laptop-<a|b|c>.png`. Then add a row to
the log below.

## Local rehearsal

[`local-rehearsal.sh`](local-rehearsal.sh) runs the same nine steps on one machine. It
simulates three laptops by giving each instance its own key folder, and casts the three
laptops' 600 ballots in parallel. Run it from the repository root with the service running
and the client built:

```bash
docs/multi-instance-demo/local-rehearsal.sh                  # local service
POLL_SERVICE_URL=<Cloud Run URL> docs/multi-instance-demo/local-rehearsal.sh   # cloud
```

It doesn't replace the three-laptop run, but it tests the same behaviour and can be run any
time. [`local-rehearsal-output.txt`](local-rehearsal-output.txt) is the output of the
recorded run below.

## Run log

| Date (UTC) | Run | Service | Laptops / testers | Result | Evidence |
|---|---|---|---|---|---|
| 2026-12-08 | Local rehearsal, 3 instances on one machine | Local, `mvn spring-boot:run` (H2), main at `d747b65` | One laptop, run by Jason Dixon | All 9 steps as expected. 600 ballots cast in parallel, all accepted; all three instances saw identical results; B and C refused delete (401), A deleted | [`local-rehearsal-output.txt`](local-rehearsal-output.txt) |
| | Three laptops | Cloud (waits for #38) | | Not run yet | |
