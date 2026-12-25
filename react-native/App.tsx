import React, { useEffect, useMemo, useState } from 'react';
import { View, Text, ScrollView, TouchableOpacity, TextInput, StyleSheet, Alert, Share, PermissionsAndroid, Platform, NativeModules, NativeEventEmitter } from 'react-native';
import AsyncStorage from '@react-native-async-storage/async-storage';
import notifee, { TriggerType, AndroidImportance } from '@notifee/react-native';
import Geolocation from '@react-native-community/geolocation';
// Built-in native compass module (android/.../CompassModule.kt).
const CompassHeading = NativeModules.CompassHeading;
const compassEmitter = CompassHeading ? new NativeEventEmitter(CompassHeading) : null;
import { structureFromTotal, monthSummary, payslip, leaveSummary, prayerTimes, qiblaBearing, hijri, dayCalc, LEAVE_TYPES, GRADE_SALARIES, PRAYERS, METHODS, IMPORTANT_DATES, DayRecord, PayslipInputs } from './src/logic';
import GUIDE from './src/guide.json';

const API = 'https://smart-salary-app.onrender.com';
const THEMES: Record<string, any> = {
  emerald: { bg: '#030806', card: '#0B1B11', accent: '#39E98B', deep: '#245B39', text: '#EFFFF5', muted: '#9FC7AE', border: '#1E4630' },
  dark: { bg: '#0A0A0A', card: '#1A1A1A', accent: '#4ADE80', deep: '#2A2A2A', text: '#F5F5F5', muted: '#A3A3A3', border: '#333333' },
  light: { bg: '#F2FBF5', card: '#FFFFFF', accent: '#15803D', deep: '#BBF7D0', text: '#052E16', muted: '#4B6355', border: '#BBE5C8' },
};
const today = () => new Date().toISOString().slice(0, 10);
const monthOf = (d: string) => d.slice(0, 7);
const fmt = (v: number) => '৳' + v.toFixed(2);
async function api(path: string, opts: any = {}, token?: string) {
  const res = await fetch(API + path, { ...opts, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(opts.headers || {}) } });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || data.message || ('HTTP ' + res.status));
  return data;
}

export default function App() {
  const [screen, setScreen] = useState('home');
  const [themeName, setThemeName] = useState('emerald');
  const T = THEMES[themeName];
  const [records, setRecords] = useState<DayRecord[]>([]);
  const [deletedKeys, setDeletedKeys] = useState<string[]>([]);
  const [profile, setProfile] = useState<any>({ name: '', ename: '', desig: '', employeeCode: '', email: '', grade: 3, salary: 19200, shift: 'General' });
  const [token, setToken] = useState('');
  const [prayerRecs, setPrayerRecs] = useState<Record<string, any>>({});
  const [qada, setQada] = useState<any[]>([]);
  const [taqwa, setTaqwa] = useState<any>({ lat: 23.8103, lon: 90.4125, place: 'ঢাকা', method: 1, school: 1, alarmOn: true, lead: 5 });
  const [loaded, setLoaded] = useState(false);

  useEffect(() => { (async () => {
    try {
      const raw = await AsyncStorage.getItem('smartSalaryRN');
      if (raw) { const s = JSON.parse(raw); setRecords(s.records || []); setDeletedKeys(s.deletedKeys || []); if (s.profile) setProfile(s.profile); setToken(s.token || ''); setPrayerRecs(s.prayerRecs || {}); setQada(s.qada || []); if (s.taqwa) setTaqwa(s.taqwa); setThemeName(s.themeName || 'emerald'); }
    } catch (e) {}
    setLoaded(true);
  })(); }, []);
  useEffect(() => { if (loaded) AsyncStorage.setItem('smartSalaryRN', JSON.stringify({ records, deletedKeys, profile, token, prayerRecs, qada, taqwa, themeName })).catch(() => {}); }, [records, deletedKeys, profile, token, prayerRecs, qada, taqwa, themeName, loaded]);

  const salary = Number(profile.salary) || 19200;
  const curMonth = monthOf(today());
  const monthRecs = records.filter(r => monthOf(r.d) === curMonth);
  const summary = useMemo(() => monthSummary(monthRecs, salary), [records, salary]);
  const times = useMemo(() => prayerTimes(new Date(), taqwa.lat, taqwa.lon, taqwa.method, taqwa.school), [taqwa]);

  const S = styles(T);
  const Header = ({ title }: any) => (
    <View style={S.header}>
      {screen !== 'home' && <TouchableOpacity onPress={() => setScreen('home')}><Text style={S.back}>← হোম</Text></TouchableOpacity>}
      <Text style={S.title}>{title}</Text>
    </View>);
  const Card = ({ children }: any) => <View style={S.card}>{children}</View>;
  const Row = ({ k, v }: any) => <View style={S.row}><Text style={S.muted}>{k}</Text><Text style={S.text}>{v}</Text></View>;
  const Btn = ({ label, onPress }: any) => <TouchableOpacity style={S.btn} onPress={onPress}><Text style={S.btnText}>{label}</Text></TouchableOpacity>;
  const Chips = ({ options, value, onChange }: any) => (
    <View style={S.chips}>{options.map((o: any) => {
      const val = Array.isArray(o) ? o[0] : o, lab = Array.isArray(o) ? o[1] : o;
      return <TouchableOpacity key={String(val)} style={[S.chip, value === val && S.chipOn]} onPress={() => onChange(val)}><Text style={value === val ? S.chipTextOn : S.text}>{lab}</Text></TouchableOpacity>;
    })}</View>);

  const Home = () => {
    const menu: [string, string][] = [['daily','দৈনিক ইনপুট'],['structure','বেতন কাঠামো'],['summary','মাসের সারসংক্ষেপ'],['payslip','পে-স্লিপ'],['leave','ছুটির হিসাব'],['history','বেতন ইতিহাস'],['report','রিপোর্ট'],['taqwa','তাকওয়া'],['profile','প্রোফাইল'],['login','লগইন'],['backup','ব্যাকআপ ও সিঙ্ক'],['settings','সেটিংস'],['admin','অ্যাডমিন প্যানেল'],['guide','অ্যাপ গাইড']];
    return <ScrollView style={S.page}><Header title="Smart Salary" />
      <Card><Text style={S.big}>{profile.name || 'স্বাগতম'}</Text><Text style={S.muted}>{profile.desig || ''} {profile.employeeCode ? '• ' + profile.employeeCode : ''}</Text>
      <Row k="মাসিক বেতন" v={fmt(salary)} /><Row k="এই মাসে আনুমানিক প্রাপ্য" v={fmt(summary.estimatedPay)} />
      <Row k="কাজের দিন / ওভারটাইম" v={`${summary.presentDays} দিন / ${summary.overtimeHours} ঘণ্টা`} />
      <Row k="আজকের ফজর — এশা" v={`${times.fajr} — ${times.isha}`} /><Row k="হিজরি" v={hijri(new Date()).text} /></Card>
      <View style={S.grid}>{menu.map(([id, label]) => <TouchableOpacity key={id} style={S.tile} onPress={() => setScreen(id)}><Text style={S.tileText}>{label}</Text></TouchableOpacity>)}</View>
      <Text style={S.footer}>© আব্দুর রহিম খান</Text></ScrollView>;
  };

  const Daily = () => {
    const [date, setDate] = useState(today());
    const existing = records.find(r => r.d === date);
    const [st, setSt] = useState(existing?.st || 'কাজ');
    const [sh, setSh] = useState(existing?.sh || profile.shift || 'General');
    const [oh, setOh] = useState(existing?.oh || 0);
    const [leaveType, setLeaveType] = useState(existing?.leaveType || 'leave');
    const preview = dayCalc({ d: date, st, sh, oh, ti: 0, ni: 0 }, salary);
    const save = () => {
      const rec: DayRecord = { d: date, st, sh, oh, ti: preview.tiffin, ni: preview.night, leaveType: st === 'ছুটি' ? leaveType : undefined };
      setRecords([...records.filter(r => r.d !== date), rec].sort((a, b) => a.d.localeCompare(b.d)));
      setDeletedKeys(deletedKeys.filter(k => k !== date));
      Alert.alert('সংরক্ষিত হয়েছে', date);
    };
    const del = () => { setRecords(records.filter(r => r.d !== date)); if (!deletedKeys.includes(date)) setDeletedKeys([...deletedKeys, date]); Alert.alert('মুছে ফেলা হয়েছে', date); };
    return <ScrollView style={S.page}><Header title="দৈনিক ইনপুট" /><Card>
      <Text style={S.label}>তারিখ (yyyy-MM-dd)</Text>
      <TextInput style={S.input} value={date} onChangeText={setDate} />
      <Text style={S.label}>ডিউটির অবস্থা</Text>
      <Chips options={['কাজ','ছুটি','সরকারি ছুটি','অনুপস্থিত','সাপ্তাহিক ছুটি']} value={st} onChange={setSt} />
      {st === 'ছুটি' && <><Text style={S.label}>ছুটির ধরন</Text><Chips options={LEAVE_TYPES} value={leaveType} onChange={setLeaveType} /></>}
      <Text style={S.label}>শিফট</Text><Chips options={['General','A','B','Off']} value={sh} onChange={setSh} />
      <Text style={S.label}>ওভারটাইম ঘণ্টা: {oh}</Text>
      <Chips options={[0,1,2,3,4,5,6,7,8,9,10,11,12]} value={oh} onChange={setOh} />
      <Row k="দিনের মজুরি" v={fmt(preview.wage)} /><Row k="ওভারটাইম বিল" v={fmt(preview.ot)} />
      <Row k="টিফিন / নাইট বিল" v={`${fmt(preview.tiffin)} / ${fmt(preview.night)}`} /><Row k="মোট" v={fmt(preview.total)} />
      <Btn label="দিনের হিসাব সংরক্ষণ করুন" onPress={save} />
      {existing && <Btn label="এই দিনের রেকর্ড মুছুন" onPress={del} />}
    </Card>
    <Card><Text style={S.big}>এই মাসের রেকর্ড</Text>
      {monthRecs.map(r => <TouchableOpacity key={r.d} onPress={() => setDate(r.d)}><Row k={r.d} v={`${r.st} • ${r.sh} • OT ${r.oh}ঘ`} /></TouchableOpacity>)}
    </Card></ScrollView>;
  };

  const Structure = () => {
    const s = structureFromTotal(salary);
    return <ScrollView style={S.page}><Header title="বেতন কাঠামো" /><Card>
      <Text style={S.label}>গ্রেড</Text>
      <Chips options={[1,2,3,4,5]} value={profile.grade} onChange={(g: number) => setProfile({ ...profile, grade: g, salary: GRADE_SALARIES[g - 1] })} />
      <Text style={S.label}>মাসিক মোট বেতন</Text>
      <TextInput style={S.input} keyboardType="numeric" value={String(profile.salary)} onChangeText={v => setProfile({ ...profile, salary: Number(v) || 0 })} />
      <Row k="মূল বেতন (Basic)" v={fmt(s.basic)} /><Row k="বাড়ি ভাড়া" v={fmt(s.house)} />
      <Row k="চিকিৎসা ভাতা" v={fmt(s.medical)} /><Row k="যাতায়াত ভাতা" v={fmt(s.travel)} />
      <Row k="খাদ্য ভাতা" v={fmt(s.food)} /><Row k="মোট বেতন" v={fmt(s.total)} />
      <Row k="ওভারটাইম হার (প্রতি ঘণ্টা)" v={fmt(s.otRate)} /><Row k="দৈনিক মজুরি" v={fmt(salary / 30)} />
    </Card></ScrollView>;
  };

  const Summary = () => <ScrollView style={S.page}><Header title="মাসের সারসংক্ষেপ" /><Card>
    <Row k="কাজের দিন" v={String(summary.presentDays)} /><Row k="অনুপস্থিত" v={String(summary.absentDays)} />
    <Row k="ছুটি" v={String(summary.leaveDays)} /><Row k="সাপ্তাহিক ছুটি" v={String(summary.weeklyOffDays)} />
    <Row k="মোট ওভারটাইম" v={summary.overtimeHours + ' ঘণ্টা'} />
    <Row k="মজুরি যোগ" v={fmt(summary.wageTotal)} /><Row k="ওভারটাইম বিল" v={fmt(summary.otTotal)} />
    <Row k="টিফিন বিল" v={fmt(summary.tiffinTotal)} /><Row k="নাইট বিল" v={fmt(summary.nightTotal)} />
    <Row k="আনুমানিক প্রাপ্য" v={fmt(summary.estimatedPay)} /></Card></ScrollView>;

  const Payslip = () => {
    const [inp, setInp] = useState<PayslipInputs>({});
    const p = payslip(monthRecs, salary, inp);
    const fields: [keyof PayslipInputs, string][] = [['arrears','বকেয়া'],['bonus','উপস্থিতি বোনাস'],['shiftBonus','শিফট ভাতা'],['festival','উৎসব বোনাস'],['adjustment','সমন্বয় (+/−)'],['fund','ভবিষ্যৎ তহবিল'],['bus','বাস ভাড়া'],['relativeDed','স্বজন'],['loan','অগ্রিম ঋণ'],['qsDed','কিউ এস'],['maternityAdjustment','মাতৃত্বকালীন সমন্বয়'],['advance','অগ্রিম'],['absenceDed','অনুপস্থিতি কর্তন'],['tax','আয়কর'],['stamp','রেভেনিউ স্ট্যাম্প'],['unpaidDed','বিনা বেতনে কর্তন']];
    const shareText = `Smart Salary পে-স্লিপ (${curMonth})\nনাম: ${profile.name}\nমূল বেতন: ${fmt(p.structure.basic)}\nবাড়ি ভাড়া: ${fmt(p.structure.house)}\nমোট বেতন: ${fmt(salary)}\nওভারটাইম: ${fmt(p.summary.otTotal)}\nমোট প্রদেয়: ${fmt(p.gross)}\nমোট কর্তন: ${fmt(p.deductions)}\nনেট প্রদেয়: ${fmt(p.net)}\n© আব্দুর রহিম খান`;
    return <ScrollView style={S.page}><Header title="পে-স্লিপ" /><Card>
      <Row k="মূল মজুরী" v={fmt(p.structure.basic)} /><Row k="বাড়ি ভাড়া" v={fmt(p.structure.house)} />
      <Row k="চিকিৎসা / যাতায়াত / খাদ্য" v={`${fmt(p.structure.medical)} / ${fmt(p.structure.travel)} / ${fmt(p.structure.food)}`} />
      <Row k="মোট বেতন" v={fmt(salary)} /><Row k="টিফিন / নাইট বিল" v={`${fmt(p.summary.tiffinTotal)} / ${fmt(p.summary.nightTotal)}`} />
      <Row k="মোট ওভারটাইম প্রদেয়" v={fmt(p.summary.otTotal)} />
      {fields.map(([k, label]) => <View key={k}><Text style={S.label}>{label}</Text>
        <TextInput style={S.input} keyboardType="numeric" value={String(inp[k] ?? '')} onChangeText={v => setInp({ ...inp, [k]: Number(v) || 0 })} /></View>)}
      <Row k="মোট প্রদেয় (Gross)" v={fmt(p.gross)} /><Row k="মোট কর্তন" v={fmt(p.deductions)} /><Row k="নেট প্রদেয়" v={fmt(p.net)} />
      <Btn label="পে-স্লিপ শেয়ার করুন" onPress={() => Share.share({ message: shareText })} />
    </Card></ScrollView>;
  };

  const Leave = () => { const l = leaveSummary(records); return <ScrollView style={S.page}><Header title="ছুটির হিসাব" /><Card>
    {l.rows.map(r => <Row key={r.type} k={r.label} v={r.days + ' দিন'} />)}
    <Row k="মোট ছুটি" v={l.totalLeave + ' দিন'} /><Row k="অনুপস্থিত" v={l.absentDays + ' দিন'} />
    <Row k="সরকারি ছুটি" v={l.govtHoliday + ' দিন'} /><Row k="সাপ্তাহিক ছুটি" v={l.weeklyOff + ' দিন'} />
  </Card></ScrollView>; };

  const History = () => {
    const months = [...new Set(records.map(r => monthOf(r.d)))].sort().reverse();
    return <ScrollView style={S.page}><Header title="বেতন ইতিহাস" />
      {months.length === 0 && <Card><Text style={S.text}>কোনো রেকর্ড নেই</Text></Card>}
      {months.map(m => { const s = monthSummary(records.filter(r => monthOf(r.d) === m), salary);
        return <Card key={m}><Text style={S.big}>{m}</Text><Row k="কাজের দিন" v={String(s.presentDays)} />
        <Row k="ওভারটাইম" v={s.overtimeHours + ' ঘণ্টা'} /><Row k="আনুমানিক প্রাপ্য" v={fmt(s.estimatedPay)} /></Card>; })}
    </ScrollView>;
  };

  const Report = () => {
    const year = today().slice(0, 4);
    const yr = records.filter(r => r.d.startsWith(year));
    const s = monthSummary(yr, salary);
    return <ScrollView style={S.page}><Header title="রিপোর্ট" /><Card>
      <Text style={S.big}>{year} সালের সারসংক্ষেপ</Text>
      <Row k="কাজের দিন" v={String(s.presentDays)} /><Row k="অনুপস্থিত" v={String(s.absentDays)} />
      <Row k="ছুটি" v={String(s.leaveDays)} /><Row k="মোট ওভারটাইম" v={s.overtimeHours + ' ঘণ্টা'} />
      <Row k="মজুরি যোগ" v={fmt(s.wageTotal)} /><Row k="ওভারটাইম বিল" v={fmt(s.otTotal)} />
      <Row k="টিফিন/নাইট" v={fmt(s.allowanceTotal)} /><Row k="মোট আনুমানিক আয়" v={fmt(s.estimatedPay)} />
      <Btn label="রিপোর্ট শেয়ার করুন" onPress={() => Share.share({ message: `Smart Salary রিপোর্ট ${year}\nকাজের দিন: ${s.presentDays}\nওভারটাইম: ${s.overtimeHours} ঘণ্টা\nমোট আনুমানিক আয়: ${fmt(s.estimatedPay)}` })} />
    </Card></ScrollView>;
  };

  const Profile = () => <ScrollView style={S.page}><Header title="প্রোফাইল" /><Card>
    {([['name','নাম (বাংলা)'],['ename','নাম (English)'],['desig','পদবি'],['employeeCode','কর্মী আইডি'],['email','ইমেইল']] as any[]).map(([k, label]) =>
      <View key={k}><Text style={S.label}>{label}</Text><TextInput style={S.input} value={profile[k] || ''} onChangeText={v => setProfile({ ...profile, [k]: v })} /></View>)}
    <Text style={S.label}>সাধারণ শিফট</Text><Chips options={['General','A','B']} value={profile.shift} onChange={(v: string) => setProfile({ ...profile, shift: v })} />
    <Btn label="সার্ভারে প্রোফাইল সংরক্ষণ" onPress={async () => {
      if (!token) return Alert.alert('লগইন প্রয়োজন');
      try { await api('/api/profile', { method: 'PATCH', body: JSON.stringify({ email: profile.email, name: profile.name, ename: profile.ename, desig: profile.desig, employeeCode: profile.employeeCode }) }, token); Alert.alert('সংরক্ষিত হয়েছে'); }
      catch (e: any) { Alert.alert('ব্যর্থ', e.message); }
    }} />
  </Card></ScrollView>;

  const Login = () => {
    const [u, setU] = useState(''); const [p, setP] = useState(''); const [busy, setBusy] = useState(false);
    const doLogin = async () => { setBusy(true);
      try { const d = await api('/api/auth/login', { method: 'POST', body: JSON.stringify({ username: u, password: p }) });
        setToken(d.token); if (d.user?.profile) setProfile({ ...profile, ...d.user.profile, employeeCode: d.user.employeeCode || profile.employeeCode });
        Alert.alert('লগইন সফল'); setScreen('home');
      } catch (e: any) { Alert.alert('লগইন ব্যর্থ', e.message); } setBusy(false); };
    const doRegister = async () => { setBusy(true);
      try { const d = await api('/api/auth/register', { method: 'POST', body: JSON.stringify({ username: u, password: p, termsAccepted: true }) });
        if (d.token) setToken(d.token); Alert.alert('রেজিস্ট্রেশন সফল'); setScreen('home');
      } catch (e: any) { Alert.alert('রেজিস্ট্রেশন ব্যর্থ', e.message); } setBusy(false); };
    return <ScrollView style={S.page}><Header title="লগইন" /><Card>
      {token ? <><Text style={S.text}>আপনি লগইন করা আছেন। অফলাইনেও অ্যাপ ব্যবহার করা যায়।</Text>
        <Btn label="লগআউট" onPress={() => setToken('')} /></>
      : <><Text style={S.label}>Username</Text><TextInput style={S.input} autoCapitalize="none" value={u} onChangeText={setU} />
        <Text style={S.label}>Password</Text><TextInput style={S.input} secureTextEntry value={p} onChangeText={setP} />
        <Btn label={busy ? 'অপেক্ষা করুন…' : 'লগইন'} onPress={doLogin} />
        <Btn label="নতুন অ্যাকাউন্ট (রেজিস্ট্রেশন)" onPress={doRegister} /></>}
    </Card></ScrollView>;
  };

  const Backup = () => {
    const [busy, setBusy] = useState(false);
    const sync = async () => {
      if (!token) return Alert.alert('লগইন প্রয়োজন');
      setBusy(true);
      try {
        const items = records.map(r => ({ key: r.d, value: r }));
        const d = await api('/api/sync/operations', { method: 'POST', body: JSON.stringify({ entity: 'day', items, deletedKeys }) }, token);
        setDeletedKeys([]);
        const state = d.state || d.data || d;
        const days = state?.day || state?.days || [];
        if (Array.isArray(days) && days.length) {
          const map = new Map(records.map(r => [r.d, r]));
          days.forEach((x: any) => { const v = x.value || x; if (v && v.d) map.set(v.d, v); });
          setRecords([...map.values()].sort((a, b) => a.d.localeCompare(b.d)));
        }
        Alert.alert('সিঙ্ক সম্পন্ন');
      } catch (e: any) { Alert.alert('সিঙ্ক ব্যর্থ', e.message); }
      setBusy(false);
    };
    return <ScrollView style={S.page}><Header title="ব্যাকআপ ও সিঙ্ক" /><Card>
      <Row k="দৈনিক রেকর্ড" v={String(records.length)} /><Row k="মোছা রেকর্ড (সিঙ্ক বাকি)" v={String(deletedKeys.length)} />
      <Btn label={busy ? 'সিঙ্ক হচ্ছে…' : 'ক্লাউড সিঙ্ক করুন'} onPress={sync} />
      <Btn label="ব্যাকআপ শেয়ার করুন (JSON)" onPress={() => Share.share({ message: JSON.stringify({ records, profile, prayerRecs, qada }) })} />
    </Card></ScrollView>;
  };

  const Settings = () => {
    const [notif, setNotif] = useState(true);
    return <ScrollView style={S.page}><Header title="সেটিংস" /><Card>
      <Text style={S.label}>থিম</Text>
      <Chips options={[['emerald','Emerald'],['dark','Dark'],['light','Light']]} value={themeName} onChange={setThemeName} />
      <Text style={S.label}>কুরআন/হাদিস নোটিফিকেশন</Text>
      <Chips options={[[true,'চালু'],[false,'বন্ধ']]} value={notif} onChange={async (v: boolean) => { setNotif(v);
        if (token) { try { await api('/api/notifications/preferences', { method: 'PUT', body: JSON.stringify({ enabled: v }) }, token); } catch (e) {} } }} />
      <Row k="সংস্করণ" v="3.0.0 (React Native)" />
    </Card></ScrollView>;
  };

  const Admin = () => {
    const [u, setU] = useState(''); const [p, setP] = useState(''); const [stats, setStats] = useState<any>(null); const [users, setUsers] = useState<any[]>([]);
    const login = async () => {
      try { const d = await api('/api/admin/login', { method: 'POST', body: JSON.stringify({ username: u, password: p }) });
        const t = d.token;
        setStats(await api('/api/admin/stats', {}, t));
        const us = await api('/api/admin/users', {}, t);
        setUsers(us.users || us || []);
      } catch (e: any) { Alert.alert('অ্যাডমিন লগইন ব্যর্থ', e.message); }
    };
    return <ScrollView style={S.page}><Header title="অ্যাডমিন প্যানেল" /><Card>
      <Text style={S.muted}>শুধু দেখার জন্য। ঝুঁকিপূর্ণ কাজ (অ্যাকাউন্ট মোছা, পাসওয়ার্ড রিসেট) ওয়েব অ্যাডমিনে থাকবে।</Text>
      <Text style={S.label}>Admin username</Text><TextInput style={S.input} autoCapitalize="none" value={u} onChangeText={setU} />
      <Text style={S.label}>Admin password</Text><TextInput style={S.input} secureTextEntry value={p} onChangeText={setP} />
      <Btn label="অ্যাডমিন লগইন" onPress={login} />
      {stats && Object.entries(stats).slice(0, 10).map(([k, v]: any) => <Row key={k} k={k} v={String(v)} />)}
      {users.slice(0, 50).map((x: any, i: number) => <Row key={i} k={x.username || x.name || String(i)} v={x.employeeCode || x.email || ''} />)}
    </Card></ScrollView>;
  };

  const Guide = () => {
    const [open, setOpen] = useState(-1);
    return <ScrollView style={S.page}><Header title="অ্যাপ গাইড" />
      {(GUIDE as any[]).map((l, i) => <Card key={i}>
        <TouchableOpacity onPress={() => setOpen(open === i ? -1 : i)}><Text style={S.big}>{l.title}</Text></TouchableOpacity>
        {open === i && l.lines.map((line: string, j: number) => <Text key={j} style={S.text}>{line}</Text>)}
      </Card>)}
    </ScrollView>;
  };

  const Taqwa = () => {
    const [sub, setSub] = useState('home');
    const [heading, setHeading] = useState(0);
    const bearing = qiblaBearing(taqwa.lat, taqwa.lon);
    useEffect(() => {
      if (sub !== 'qibla' || !CompassHeading || !compassEmitter) return;
      const subListener = compassEmitter.addListener('CompassHeading', ({ heading: h }: any) => setHeading(h));
      CompassHeading.start(3);
      return () => { subListener.remove(); CompassHeading.stop(); };
    }, [sub]);
    const scheduleAlarms = async () => {
      try {
        if (Platform.OS === 'android' && Number(Platform.Version) >= 33) await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
        await notifee.requestPermission();
        const channelId = await notifee.createChannel({ id: 'prayer', name: 'নামাজের অ্যালার্ম', importance: AndroidImportance.HIGH });
        await notifee.cancelTriggerNotifications();
        for (let dayOffset = 0; dayOffset < 7; dayOffset++) {
          const date = new Date(); date.setDate(date.getDate() + dayOffset);
          const t: any = prayerTimes(date, taqwa.lat, taqwa.lon, taqwa.method, taqwa.school);
          for (const [id, name] of PRAYERS) {
            const [hh, mm] = t[id].split(':').map(Number);
            const when = new Date(date); when.setHours(hh, mm - taqwa.lead, 0, 0);
            if (when.getTime() > Date.now()) {
              await notifee.createTriggerNotification(
                { title: name + ' নামাজের সময়', body: `${name} ${t[id]} — প্রস্তুতি নিন`, android: { channelId, pressAction: { id: 'default' } } },
                { type: TriggerType.TIMESTAMP, timestamp: when.getTime() });
            }
          }
        }
        Alert.alert('অ্যালার্ম সেট হয়েছে', `আগামী ৭ দিন, ${taqwa.lead} মিনিট আগে মনে করিয়ে দেবে`);
      } catch (e: any) { Alert.alert('অ্যালার্ম ব্যর্থ', e.message); }
    };
    const gps = async () => {
      try {
        if (Platform.OS === 'android') await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION);
        Geolocation.getCurrentPosition(
          pos => { setTaqwa({ ...taqwa, lat: pos.coords.latitude, lon: pos.coords.longitude, place: 'GPS অবস্থান' }); Alert.alert('অবস্থান পাওয়া গেছে'); },
          err => Alert.alert('GPS ব্যর্থ', err.message), { enableHighAccuracy: true, timeout: 15000 });
      } catch (e: any) { Alert.alert('GPS ব্যর্থ', e.message); }
    };
    const dayKey = today();
    const setPrayer = (id: string, patch: any) => {
      const cur = prayerRecs[dayKey]?.[id] || { sunnah: false, fard: false, nafl: false, location: 'মসজিদ', method: 'জামাতে' };
      setPrayerRecs({ ...prayerRecs, [dayKey]: { ...(prayerRecs[dayKey] || {}), [id]: { ...cur, ...patch } } });
    };
    const subs: [string, string][] = [['home','সময়সূচী'],['daily','দৈনিক হিসাব'],['qada','কাজা'],['calendar','ক্যালেন্ডার'],['qibla','কিবলা'],['talim','তালিম'],['setup','সেটিংস']];
    return <ScrollView style={S.page}><Header title="তাকওয়া" />
      <Chips options={subs} value={sub} onChange={setSub} />
      {sub === 'home' && <Card>
        <Row k="অবস্থান" v={taqwa.place} /><Row k="হিজরি" v={hijri(new Date()).text} />
        {PRAYERS.map(([id, name]) => <Row key={id} k={name} v={(times as any)[id]} />)}
        <Row k="সূর্যোদয়" v={times.sunrise} /><Row k="সূর্যাস্ত" v={times.sunset} />
        <Row k="সেহরির শেষ সময়" v={times.sehriEnd} /><Row k="ইফতার" v={times.iftar} />
        <Text style={S.muted}>স্থানীয় মসজিদ বা ইসলামিক ফাউন্ডেশনের প্রকাশিত সময় থাকলে সেটিকে অগ্রাধিকার দিন।</Text>
      </Card>}
      {sub === 'daily' && <Card>
        <Btn label="পাঁচ ওয়াক্তই জামাতে পড়েছি" onPress={() => { const all: any = {}; PRAYERS.forEach(([id]) => all[id] = { sunnah: true, fard: true, nafl: false, location: 'মসজিদ', method: 'জামাতে' }); setPrayerRecs({ ...prayerRecs, [dayKey]: all }); }} />
        {PRAYERS.map(([id, name]) => { const r = prayerRecs[dayKey]?.[id] || {};
          return <View key={id} style={S.prayerBox}><Text style={S.big}>{name} — {(times as any)[id]}</Text>
            <Chips options={[[true,'সুন্নত ✓'],[false,'সুন্নত']]} value={!!r.sunnah} onChange={(v: boolean) => setPrayer(id, { sunnah: v })} />
            <Chips options={[[true,'ফরজ ✓'],[false,'ফরজ']]} value={!!r.fard} onChange={(v: boolean) => setPrayer(id, { fard: v })} />
            <Chips options={[[true,'নফল ✓'],[false,'নফল']]} value={!!r.nafl} onChange={(v: boolean) => setPrayer(id, { nafl: v })} />
            <Chips options={['মসজিদ','বাড়ি','অন্য স্থান']} value={r.location || 'মসজিদ'} onChange={(v: string) => setPrayer(id, { location: v })} />
            <Chips options={['জামাতে','একা']} value={r.method || 'জামাতে'} onChange={(v: string) => setPrayer(id, { method: v })} />
            <Btn label={name + ' কাজা তালিকায় যোগ করুন'} onPress={() => setQada([...qada, { id: Date.now(), prayerId: id, prayerName: name, originalDate: dayKey, status: 'pending' }])} />
          </View>; })}
      </Card>}
      {sub === 'qada' && <Card>
        {qada.filter(q => q.status === 'pending').length === 0 && <Text style={S.text}>বাকি কাজা নেই। আলহামদুলিল্লাহ।</Text>}
        {qada.map(q => <View key={q.id}><Row k={`${q.prayerName} (${q.originalDate})`} v={q.status === 'pending' ? 'বাকি' : 'আদায় হয়েছে'} />
          {q.status === 'pending' && <Btn label="কাজা আদায় করেছি" onPress={() => setQada(qada.map(x => x.id === q.id ? { ...x, status: 'done', completed: today() } : x))} />}</View>)}
      </Card>}
      {sub === 'calendar' && <Card>
        <Row k="আজকের হিজরি" v={hijri(new Date()).text} />
        <Text style={S.muted}>চাঁদ দেখা ঘোষণায় এক দিন পার্থক্য হতে পারে।</Text>
        {IMPORTANT_DATES.map(([d, name]) => <Row key={d} k={d} v={name} />)}
        <Row k="সেহরির শেষ সময়" v={times.sehriEnd} /><Row k="ইফতার" v={times.iftar} />
      </Card>}
      {sub === 'qibla' && <Card>
        <Row k="কিবলার দিক (উত্তর থেকে)" v={bearing.toFixed(2) + '°'} />
        <Row k="ফোনের বর্তমান দিক" v={heading.toFixed(0) + '°'} />
        <Text style={[S.big, { textAlign: 'center', fontSize: 64, transform: [{ rotate: `${bearing - heading}deg` }] }]}>⬆</Text>
        <Text style={S.muted}>তীরটি কিবলার দিকে ঘুরবে। ফোন সমতল ধরে রাখুন, ধাতব বস্তু থেকে দূরে থাকুন।</Text>
      </Card>}
      {sub === 'talim' && <Card>
        <Text style={S.big}>প্রতিদিনের তালিম</Text>
        <Text style={S.text}>তালিমের পাঠসমূহের ধর্মীয় যাচাই (কারী/আলেম ও উৎস) এখনো সম্পন্ন হয়নি, তাই পাঠের লেখা এখানে যোগ করা হয়নি। যাচাই শেষ হলে যোগ করা হবে।</Text>
      </Card>}
      {sub === 'setup' && <Card>
        <Text style={S.label}>হিসাব পদ্ধতি</Text><Chips options={METHODS} value={taqwa.method} onChange={(v: number) => setTaqwa({ ...taqwa, method: v })} />
        <Text style={S.label}>মাযহাব (আসর)</Text><Chips options={[[1,'হানাফি'],[0,'শাফেয়ি']]} value={taqwa.school} onChange={(v: number) => setTaqwa({ ...taqwa, school: v })} />
        <Text style={S.label}>অক্ষাংশ / দ্রাঘিমাংশ</Text>
        <TextInput style={S.input} keyboardType="numeric" value={String(taqwa.lat)} onChangeText={v => setTaqwa({ ...taqwa, lat: Number(v) || 0 })} />
        <TextInput style={S.input} keyboardType="numeric" value={String(taqwa.lon)} onChangeText={v => setTaqwa({ ...taqwa, lon: Number(v) || 0 })} />
        <Btn label="GPS দিয়ে অবস্থান নিন" onPress={gps} />
        <Text style={S.label}>অ্যালার্ম কত মিনিট আগে</Text>
        <Chips options={[0,5,10,15]} value={taqwa.lead} onChange={(v: number) => setTaqwa({ ...taqwa, lead: v })} />
        <Btn label="নামাজের অ্যালার্ম চালু করুন (৭ দিন)" onPress={scheduleAlarms} />
        <Btn label="অ্যালার্ম বন্ধ করুন" onPress={async () => { await notifee.cancelTriggerNotifications(); Alert.alert('অ্যালার্ম বন্ধ হয়েছে'); }} />
      </Card>}
    </ScrollView>;
  };

  if (!loaded) return <View style={[S.page, { justifyContent: 'center', alignItems: 'center' }]}><Text style={S.big}>Smart Salary</Text></View>;
  switch (screen) {
    case 'daily': return <Daily />;
    case 'structure': return <Structure />;
    case 'summary': return <Summary />;
    case 'payslip': return <Payslip />;
    case 'leave': return <Leave />;
    case 'history': return <History />;
    case 'report': return <Report />;
    case 'profile': return <Profile />;
    case 'login': return <Login />;
    case 'backup': return <Backup />;
    case 'settings': return <Settings />;
    case 'admin': return <Admin />;
    case 'guide': return <Guide />;
    case 'taqwa': return <Taqwa />;
    default: return <Home />;
  }
}

function styles(T: any) {
  return StyleSheet.create({
    page: { flex: 1, backgroundColor: T.bg, padding: 16 },
    header: { flexDirection: 'row', alignItems: 'center', gap: 12, marginBottom: 12, marginTop: 8 },
    back: { color: T.accent, fontSize: 16 },
    title: { color: T.text, fontSize: 24, fontWeight: 'bold' },
    card: { backgroundColor: T.card, borderColor: T.border, borderWidth: 1, borderRadius: 16, padding: 16, marginBottom: 14 },
    big: { color: T.text, fontSize: 18, fontWeight: 'bold', marginBottom: 6 },
    text: { color: T.text, fontSize: 15, marginVertical: 3 },
    muted: { color: T.muted, fontSize: 14, marginVertical: 3 },
    label: { color: T.muted, fontSize: 14, marginTop: 12, marginBottom: 6 },
    row: { flexDirection: 'row', justifyContent: 'space-between', paddingVertical: 6, borderBottomColor: T.border, borderBottomWidth: 1 },
    input: { backgroundColor: T.bg, color: T.text, borderColor: T.border, borderWidth: 1, borderRadius: 10, padding: 10, fontSize: 16 },
    btn: { backgroundColor: T.deep, borderRadius: 12, padding: 14, alignItems: 'center', marginTop: 14 },
    btnText: { color: T.accent, fontSize: 16, fontWeight: 'bold' },
    chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
    chip: { borderColor: T.border, borderWidth: 1, borderRadius: 20, paddingHorizontal: 14, paddingVertical: 8 },
    chipOn: { backgroundColor: T.accent },
    chipTextOn: { color: '#052E16', fontWeight: 'bold' },
    grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 10 },
    tile: { backgroundColor: T.card, borderColor: T.border, borderWidth: 1, borderRadius: 16, padding: 18, width: '47%' },
    tileText: { color: T.text, fontSize: 16, fontWeight: 'bold', textAlign: 'center' },
    footer: { color: T.muted, textAlign: 'center', marginVertical: 20 },
    prayerBox: { borderTopColor: T.border, borderTopWidth: 1, paddingVertical: 12 },
  });
}
