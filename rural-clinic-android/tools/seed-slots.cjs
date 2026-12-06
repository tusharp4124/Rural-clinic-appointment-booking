const { initializeApp, applicationDefault } = require('firebase-admin/app');
const { getFirestore, Timestamp } = require('firebase-admin/firestore');

async function seed() {
  const projectId = process.argv[2];
  if (!projectId) throw new Error('Usage: node tools/seed-slots.cjs YOUR_FIREBASE_PROJECT_ID');
  const db = getFirestore(initializeApp({ credential: applicationDefault(), projectId }));
  const today = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kolkata', year: 'numeric', month: '2-digit', day: '2-digit'
  }).formatToParts(new Date());
  const part = (type) => Number(today.find((item) => item.type === type).value);
  const clinics = [
    ['demo-river', 'River Road Clinic (Demo)', 'General consultation'],
    ['demo-market', 'Market Road Clinic (Demo)', 'General consultation']
  ];
  let created = 0;
  for (let offset = 1; offset <= 7; offset++) {
    const date = new Date(Date.UTC(part('year'), part('month') - 1, part('day') + offset))
      .toISOString().slice(0, 10);
    for (const [id, clinic, service] of clinics) {
      for (const time of ['10:00', '11:30', '15:00']) {
        const ref = db.collection('slots').doc(id + '-' + date + '-' + time.replace(':', ''));
        try {
          await ref.create({
            clinic, service, booked: false,
            startsAt: Timestamp.fromDate(new Date(date + 'T' + time + ':00+05:30'))
          });
          created++;
        } catch (error) {
          if (error.code !== 6) throw error;
        }
      }
    }
  }
  console.log('Created ' + created + ' future slots. Existing slots were preserved.');
}
seed().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
