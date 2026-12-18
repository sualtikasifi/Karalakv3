/**
 * Runs one of the league's scheduled tasks as a plain script — no Cloud
 * Functions runtime involved — so they can run from a GitHub Actions cron
 * instead. Cloud Functions require the Blaze plan regardless of how they're
 * deployed, which this project is deliberately staying off of; these four
 * tasks are all schedule-based (nothing here reacts to a live Firestore
 * write), so a cron script is a straight substitute; only the two
 * event-triggered functions in index.ts (onInviteCreated, clampImpossibleScores)
 * genuinely need Cloud Functions and stay undeployed until that changes.
 *
 * Authenticates the same way the rules/indexes deploy does: `admin.initializeApp()`
 * reads GOOGLE_APPLICATION_CREDENTIALS, which .github/workflows/league-scheduler.yml
 * points at a file written from the FIREBASE_SERVICE_ACCOUNT secret.
 *
 * Importing "./index" both defines the (undeployed) Cloud Functions and runs
 * its top-level `admin.initializeApp()` — safe here since a plain script
 * never touches the Cloud Functions runtime those definitions belong to.
 */
import {
  runBuildGlobalLeaderboard,
  runCleanupAbandonedRooms,
  runFinalizeLeaguePeriod,
  runGrantReferralRewards,
} from "./index";
import * as admin from "firebase-admin";
import { runProcessAdminCommands, runPruneCoupons, runRefreshCoupons, runRollupStats, runSetMaintenance } from "./adminTasks";
import { runNotifyDuels } from "./duelPush";
import { runMigrateWebEmails, runProcessDeletions } from "./maintenance";
import { runEconomyWatch } from "./watchdog";
import { runAdminDigest, runAdminWatch } from "./adminAlerts";
import { runPlayReviews } from "./playReviews";
import { runPlayVitals } from "./playVitals";
import { runPlayGrowth } from "./playGrowth";

const tasks: Record<string, () => Promise<void>> = {
  "build-global-leaderboard": runBuildGlobalLeaderboard,
  "finalize-league-period": runFinalizeLeaguePeriod,
  // Nightly: abandoned rooms, expired guess links, dormant friend streaks and duels idle for 30 days (see maintenance.ts).
  "cleanup-abandoned-rooms": runCleanupAbandonedRooms,
  "grant-referral-rewards": runGrantReferralRewards,
  // Daily: removes the accounts that asked to be deleted (see maintenance.ts).
  "process-deletions": runProcessDeletions,
  // One-off: moves browser accounts off the old @users.karalak.app address domain (see maintenance.ts).
  "migrate-web-emails": runMigrateWebEmails,
  // Hourly: what the developer panel asked for (gifts, broadcasts) and XP events planned ahead (see adminTasks.ts).
  "process-admin-commands": runProcessAdminCommands,
  // Every few minutes: tells a friend about a duel sent to them, and the challenger when it has been played (see duelPush.ts).
  "notify-duels": runNotifyDuels,
  // Nightly: folds the day's statistics rows into one adminSummary document.
  "rollup-stats": runRollupStats,
  // By hand only (maintenance.yml): the app-free way to switch maintenance mode, should the app itself be unreachable.
  "maintenance-on": () => runSetMaintenance(true),
  "maintenance-off": () => runSetMaintenance(false),
  // Hourly: a push to the players when a new coupon code is out (two documents read, see adminTasks.ts).
  "refresh-coupons": runRefreshCoupons,
  // Nightly: deletes the codes that ended or were used up over a week ago and rewrites config/coupons.
  "prune-coupons": runPruneCoupons,
  // Nightly, after the statistics roll-up: the economy watchdog (unexplained gold, gold moved between accounts, see watchdog.ts).
  "economy-watch": async () => {
    await runEconomyWatch();
  },
  // Hourly, after the panel's commands: pushes to the developer's phones (a job failed or stopped, a backlog, the night's
  // economy findings) and, once a day from 09:00 Istanbul, the morning digest (see adminAlerts.ts).
  "admin-watch": async () => {
    await runAdminWatch();
  },
  // By hand only: the morning digest right now, to see what it looks like.
  "admin-digest": async () => {
    await runAdminDigest();
  },
  // Hourly, before admin-watch: Google Play's reviews of the week; thank-yous for the happy ones, the rest wait in the
  // panel, and the replies approved there go out (see playReviews.ts).
  "play-reviews": async () => {
    await runPlayReviews();
  },
  // Nightly: Play's crash and ANR rates and the worst crashes, which become GitHub issues (see playVitals.ts).
  "play-vitals": async () => {
    await runPlayVitals();
  },
  // Nightly: Play's install reports and Google Analytics' users for the panel's growth page (see playGrowth.ts).
  "play-growth": async () => {
    await runPlayGrowth();
  },
};

/** Leaves the task's last run where the developer panel's "Arka plan işleri" tab can read it. */
async function recordRun(task: string, ok: boolean, error?: unknown): Promise<void> {
  try {
    await admin.firestore().doc(`adminJobs/${task}`).set({
      lastRunAt: admin.firestore.FieldValue.serverTimestamp(),
      ok,
      error: ok ? "" : String(error instanceof Error ? error.message : error).slice(0, 300),
    });
  } catch (e) {
    console.error("Could not record the run", e);
  }
}

const taskName = process.argv[2];
const run = tasks[taskName];

if (!run) {
  console.error(`Unknown task "${taskName}". Expected one of: ${Object.keys(tasks).join(", ")}`);
  process.exit(1);
}

run()
  .then(async () => {
    await recordRun(taskName, true);
    process.exit(0);
  })
  .catch(async (err) => {
    console.error(err);
    await recordRun(taskName, false, err);
    process.exit(1);
  });
