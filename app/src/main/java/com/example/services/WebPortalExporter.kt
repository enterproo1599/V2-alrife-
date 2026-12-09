package com.example.services

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.google.firebase.FirebaseApp
import java.io.File

/**
 * Generates a ready-to-publish HTML/JS Connected Live Web Dashboard file ("موقع بلوج / لوحة حية")
 * wired directly to this project's Firebase Authentication & Firestore named database
 * so any update in the Android app reflects immediately on the website and vice-versa.
 */
object WebPortalExporter {

    private fun escHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun buildLiveHtmlPortal(context: Context, appTitle: String, officeName: String, clientName: String, engineerCredit: String): String {
        val safeTitle = escHtml(appTitle)
        val safeOffice = escHtml(officeName)
        val safeClient = escHtml(clientName)
        val safeEng = escHtml(engineerCredit)
        val opts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
        val apiKey = opts?.apiKey.orEmpty()
        val projectId = opts?.projectId.orEmpty().ifBlank { "gen-lang-client-0453109611" }
        val appId = opts?.applicationId.orEmpty()
        val authDomain = "$projectId.firebaseapp.com"
        val dbId = context.getString(R.string.firestore_database_id)

        return """
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeTitle — البوابة السحابية الحية</title>
  <link href="https://fonts.googleapis.com/css2?family=Cairo:wght@400;600;800&display=swap" rel="stylesheet" />
  <style>
    :root { --navy: #0f172a; --slate: #1e293b; --gold: #d4a344; --bg: #f8f6f1; --green: #059669; }
    * { box-sizing: border-box; font-family: 'Cairo', sans-serif; }
    body { margin: 0; background: var(--bg); color: var(--navy); }
    header { background: var(--navy); color: #fde68a; padding: 18px 24px; border-bottom: 3px solid var(--gold); display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; }
    .badge { background: rgba(212,163,68,0.18); border: 1px solid var(--gold); padding: 4px 12px; border-radius: 999px; font-size: 13px; color: #fde68a; }
    main { max-width: 1120px; margin: 24px auto; padding: 0 16px; }
    .card { background: #fff; border: 1px solid #e2ddd3; border-radius: 16px; padding: 18px; margin-bottom: 18px; box-shadow: 0 4px 14px rgba(15,23,42,0.05); }
    button { background: var(--navy); color: #fde68a; border: 1px solid var(--gold); border-radius: 10px; padding: 10px 18px; cursor: pointer; font-weight: 700; }
    button.primary { background: var(--gold); color: var(--navy); }
    input, select { padding: 9px 12px; border: 1px solid #cbd5e1; border-radius: 10px; font-size: 14px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 12px; }
    table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 14px; }
    th, td { padding: 10px; border-bottom: 1px solid #e2e8f0; text-align: right; }
    th { background: #f1f5f9; }
    .live-dot { display: inline-block; width: 10px; height: 10px; border-radius: 50%; background: var(--green); margin-left: 6px; }
  </style>
</head>
<body>
  <header>
    <div>
      <h2 style="margin:0">$safeTitle</h2>
      <small style="color:#cbd5e1">$safeOffice | $safeClient</small>
    </div>
    <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
      <span class="badge"><span class="live-dot"></span>مزامنة حية مع تطبيق الأندرويد</span>
      <button id="authBtn" class="primary">تسجيل الدخول بحساب Google</button>
    </div>
  </header>

  <main>
    <div id="authNotice" class="card">
      <h3>ربط البوابة الحية</h3>
      <p>قم بتسجيل الدخول بنفس حساب Google المستخدم في التطبيق لتظهر مشاريعك وتتحدث تلقائياً، أو أضف التعديلات من الموقع لتنزل فوراً على هواتف المهندسين.</p>
    </div>

    <div id="portalArea" style="display:none">
      <div class="card grid">
        <div>
          <label>المشروع النشط</label><br/>
          <select id="projectSelect" style="width:100%;margin-top:6px"></select>
        </div>
        <div><strong>إجمالي الطول المستهدف:</strong><div id="kpiLen" style="font-size:22px;font-weight:800">-</div></div>
        <div><strong>عدد القطاعات:</strong><div id="kpiSec" style="font-size:22px;font-weight:800">-</div></div>
        <div><strong>حالة الاتصال:</strong><div style="color:var(--green);font-weight:700">متصل بالقاعدة الحية</div></div>
      </div>

      <div class="card">
        <h3>إضافة / تعديل قطاع من الموقع (يتزامن فوراً مع التطبيق)</h3>
        <div class="grid">
          <input id="inRoad" placeholder="كود الطريق (مثال SR10)" />
          <input id="inCompany" placeholder="اسم الشركة (مثال الخليج)" />
          <select id="inItem">
            <option value="form">فرمة (Subgrade)</option>
            <option value="g1">زلطية أولى (G1)</option>
            <option value="g2">زلطية ثانية (G2)</option>
            <option value="cut">حفر / أحواض</option>
            <option value="fill">ردم</option>
          </select>
          <input id="inFrom" type="number" placeholder="من محطة (بالمتر)" />
          <input id="inTo" type="number" placeholder="إلى محطة (بالمتر)" />
          <button id="addSecBtn" class="primary">حفظ ومزامنة فورية</button>
        </div>
      </div>

      <div class="card">
        <h3>أحدث قطاعات التنفيذ</h3>
        <table>
          <thead><tr><th>الطريق</th><th>الشركة</th><th>البند</th><th>من</th><th>إلى</th><th>الحالة</th><th>التاريخ</th></tr></thead>
          <tbody id="secBody"></tbody>
        </table>
      </div>
    </div>
  </main>

  <footer style="text-align:center;padding:18px;color:#64748b;font-size:13px">
    $safeEng
  </footer>

  <script type="module">
    import { initializeApp } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-app.js";
    import { getAuth, GoogleAuthProvider, signInWithPopup, signOut, onAuthStateChanged } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-auth.js";
    import { getFirestore, collection, query, where, onSnapshot, doc, setDoc, serverTimestamp } from "https://www.gstatic.com/firebasejs/11.0.1/firebase-firestore.js";

    const firebaseConfig = {
      apiKey: "$apiKey",
      authDomain: "$authDomain",
      projectId: "$projectId",
      appId: "$appId"
    };
    const app = initializeApp(firebaseConfig);
    const auth = getAuth(app);
    const db = getFirestore(app, "$dbId");

    let currentUser = null;
    let projects = [];
    let unsubSections = null;

    const authBtn = document.getElementById("authBtn");
    const portalArea = document.getElementById("portalArea");
    const authNotice = document.getElementById("authNotice");
    const projectSelect = document.getElementById("projectSelect");

    authBtn.onclick = async () => {
      if (currentUser) await signOut(auth);
      else await signInWithPopup(auth, new GoogleAuthProvider());
    };

    function esc(v) {
      return String(v ?? "").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;").replace(/'/g,"&#39;");
    }

    onAuthStateChanged(auth, (user) => {
      currentUser = user;
      authBtn.textContent = user ? ("خروج (" + (user.displayName || user.email) + ")") : "تسجيل الدخول بحساب Google";
      portalArea.style.display = user ? "block" : "none";
      authNotice.style.display = user ? "none" : "block";
      if (!user) return;

      const pq = query(collection(db, "projects"), where("memberUids", "array-contains", user.uid));
      onSnapshot(pq, (snap) => {
        projects = snap.docs.map(d => ({ id: d.id, ...d.data() }));
        projectSelect.innerHTML = projects.map(p => `<option value="${'$'}{esc(p.id)}">${'$'}{esc(p.name)}</option>`).join("");
        if (projects.length > 0) subscribeProject(projects[0].id);
      });
    });

    projectSelect.onchange = () => subscribeProject(projectSelect.value);

    function subscribeProject(pid) {
      if (!pid || !currentUser) return;
      if (unsubSections) unsubSections();
      const proj = projects.find(p => p.id === pid);
      document.getElementById("kpiLen").textContent = (((proj?.totalTargetLengthM || 0) / 1000).toFixed(2)) + " كم";

      const sq = query(collection(db, "projects", pid, "sections"), where("memberUids", "array-contains", currentUser.uid));
      unsubSections = onSnapshot(sq, (snap) => {
        const rows = snap.docs.map(d => ({ id: d.id, ...d.data() }));
        document.getElementById("kpiSec").textContent = rows.length;
        document.getElementById("secBody").innerHTML = rows.slice(0, 80).map(r => `
          <tr>
            <td><strong>${'$'}{esc(r.assetCode)}</strong></td>
            <td>${'$'}{esc(r.companyName)}</td>
            <td>${'$'}{esc(r.workItemKey)}</td>
            <td>${'$'}{esc(r.fromM)}</td>
            <td>${'$'}{esc(r.toM)}</td>
            <td>${'$'}{esc(r.status)}</td>
            <td>${'$'}{esc(r.workDate || "")}</td>
          </tr>
        `).join("");
      });
    }

    document.getElementById("addSecBtn").onclick = async () => {
      const pid = projectSelect.value;
      if (!pid || !currentUser) return alert("اختر مشروعاً أولاً");
      const road = document.getElementById("inRoad").value.trim().toUpperCase();
      const comp = document.getElementById("inCompany").value.trim() || "عام";
      const item = document.getElementById("inItem").value;
      const f = parseInt(document.getElementById("inFrom").value || "0", 10);
      const t = parseInt(document.getElementById("inTo").value || "0", 10);
      if (!road || Number.isNaN(f) || Number.isNaN(t) || t <= f) return alert("أدخل كود الطريق ومحطات صحيحة");

      const proj = projects.find(p => p.id === pid);
      const secId = "web_sec_" + Date.now();
      const safeAssetId = ("asset_" + road.replace(/[^a-zA-Z0-9_-]/g, "_")).slice(0, 110);
      await setDoc(doc(db, "projects", pid, "sections", secId), {
        projectId: pid,
        memberUids: proj?.memberUids || [currentUser.uid],
        assetId: safeAssetId,
        assetCode: road,
        companyName: comp,
        workItemKey: item,
        fromM: f,
        toM: t,
        status: "done",
        workDate: new Date().toISOString().slice(0, 10),
        dedupHash: "web_" + secId,
        updatedBy: currentUser.uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
      alert("تمت الإضافة والمزامنة الفورية مع تطبيقات الفريق!");
    };
  </script>
</body>
</html>
        """.trimIndent()
    }

    fun exportHtmlFileUri(
        context: Context,
        appTitle: String,
        officeName: String,
        clientName: String,
        engineerCredit: String
    ): Uri {
        val html = buildLiveHtmlPortal(context, appTitle, officeName, clientName, engineerCredit)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "live_web_dashboard.html")
        file.writeText(html, Charsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
