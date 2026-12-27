package io.vela.client;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.prefs.Preferences;

public final class Desktop extends JFrame {
    static boolean english;
    static String tr(String s){return english?Lang.english(s):s;}
    static void translate(Component c){
        if(c instanceof JLabel)((JLabel)c).setText(tr(((JLabel)c).getText()));
        if(c instanceof AbstractButton)((AbstractButton)c).setText(tr(((AbstractButton)c).getText()));
        if(c instanceof Container)for(Component child:((Container)c).getComponents())translate(child);
    }
    static final Color BG=new Color(0x101923),CARD=new Color(0x1B2A38),TEXT=new Color(0xEEF6FF),
        MUTE=new Color(0xA8BDCF),BLUE=new Color(0x8AD7FF),WARN=new Color(0xFFC391);
    final Preferences store=Preferences.userNodeForPackage(Desktop.class);
    final JTextArea source=area(5),policy=area(8);
    final JButton addRule=button("+ Правило",false);
    final JCheckBox access=new JCheckBox("Обход блокировок  ·  Россия и другие страны");
    final JComboBox<String> servers=new JComboBox<>();
    final JButton connect=button("Подключить",true),load=button("Разобрать список",false),save=button("Запомнить правила",false);
    final JLabel status=label("Отключено",15,BLUE);
    final ArrayList<Profile> items=new ArrayList<>();
    volatile Process helper;
    volatile boolean stopping;
    boolean working;
    volatile Benchmark benchmark,manual;
    JButton appPanel(){
        JButton b=button("SOCKS5",false);
        b.addActionListener(event->{
            Benchmark params=manual;
            if(params==null){
                message(english?"Select an app server in settings, then connect. Leave the process name blank for manual routing.":"Выбери сервер приложения в настройках и подключись. Для ручной настройки оставь имя процесса пустым.");
                return;
            }
            showPassword(params);
        });
        return b;
    }
    boolean strict,refreshing;
    int refreshHours;
    long nextRefresh;
    String resolver=Options.DOH,appName="",target="",backup="";
    final Set<String> favorites=new HashSet<>();
    final JLabel quota=label("Конфигурации остаются в памяти до выхода.",13,MUTE);
    final Options.Journal journal=new Options.Journal();
    final JButton options=button("Настройки",false),presets=button("Меню",false),favorite=button("★",false),speed=button("Скорость",false);
    final JButton file=button("Файл",false),archive=button("Копия",false),restore=button("Открыть копию",false);
    JPanel actions(JComponent... buttons){
        JPanel row=new JPanel(new GridLayout(1,buttons.length,8,0));row.setOpaque(false);
        for(JComponent b:buttons){b.setBorder(new EmptyBorder(10,4,10,4));row.add(b);}
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE,41));return row;
    }
    void pick(){
        JFileChooser picker=new JFileChooser();
        if(picker.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        try{
            byte[] data=Profile.read(new FileInputStream(picker.getSelectedFile()),Profile.LIMIT);
            source.setText(new String(data,StandardCharsets.UTF_8));read();
        }catch(Exception e){message("Не удалось прочитать файл");}
    }
    void showPassword(Benchmark params){
        if(params==null||params!=manual)return;
        JPasswordField key=new JPasswordField(24);
        key.setText(params.secret);key.setEditable(false);
        char mask=key.getEchoChar();
        JCheckBox show=new JCheckBox(english?"Show for 20 seconds":"Показать на 20 секунд");
        javax.swing.Timer timer=new javax.swing.Timer(20000,e->show.setSelected(false));
        timer.setRepeats(false);
        show.addItemListener(e->{
            if(show.isSelected()&&params==manual){key.setEchoChar((char)0);timer.restart();}
            else{key.setEchoChar(mask);timer.stop();}
        });
        try{
            JOptionPane.showMessageDialog(this,new Object[]{
                english?"Set SOCKS5 with remote DNS in your app.":"Выбери в приложении SOCKS5 с DNS через прокси.",
                "127.0.0.1  ·  "+params.port,"User   vela",english?"Session password":"Пароль на время сеанса",key,show},
                "SOCKS5",JOptionPane.PLAIN_MESSAGE);
        }finally{timer.stop();key.setText("");}
    }
    boolean copyOpen;
    void saveCopy(boolean save){
        if(working||refreshing||copyOpen||!load.isEnabled())return;
        if(save&&items.isEmpty()){message("Добавь серверы");return;}
        copyOpen=true;
        try{copyDialog(save);}finally{copyOpen=false;}
    }
    private void copyDialog(boolean save){
        JFileChooser picker=new JFileChooser();
        if(save)picker.setSelectedFile(new File("Vela.vela"));
        if((save?picker.showSaveDialog(this):picker.showOpenDialog(this))!=JFileChooser.APPROVE_OPTION)return;
        Path file=picker.getSelectedFile().toPath();
        if(save&&Files.exists(file)){message("Выбери новое имя файла");return;}
        JPasswordField password=new JPasswordField(24),repeat=new JPasswordField(24);
        JCheckBox include=new JCheckBox(english?"Include subscription URLs and saved groups":"Включить ссылки подписок и сохранённые группы");
        String url=imported.startsWith("https://")&&imported.equals(source.getText().trim())?imported:"";
        include.setEnabled(!url.isEmpty()||!feeds.isEmpty());
        ArrayList<Object> fields=new ArrayList<>();
        fields.add(english?"Password (12–256 characters)":"Пароль от 12 до 256 символов");fields.add(password);
        if(save){
            fields.add(english?"Repeat password":"Повтори пароль");fields.add(repeat);fields.add(include);
            fields.add(english?"Only protected profiles. Keep the password separately.":"Только защищённые профили. Храни пароль отдельно.");
        }else fields.add(english?"Replaces current list and groups. Auto-refresh will be off.":"Заменит список и группы. Автообновление будет выключено.");
        char[] secret=null,confirm=null;
        try{
            if(JOptionPane.showConfirmDialog(this,fields.toArray(),"Vela",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
            secret=password.getPassword();confirm=repeat.getPassword();
            password.setText("");repeat.setText("");
            if(secret.length<12||secret.length>256){message("Пароль от 12 до 256 символов");return;}
            if(save){
                if(!Arrays.equals(secret,confirm)){message("Пароли не совпадают");return;}
                int index=servers.getSelectedIndex();
                String selected=index<0?"":items.get(index).id;
                JSONObject data=ProtectedCopy.snapshot(items,favorites,policy.getText(),resolver,access.isSelected(),
                    selected,include.isSelected()?url:"",include.isSelected()?feeds.values():Collections.emptyList());
                ProtectedCopy.save(file,data,secret);
                message(include.isSelected()?"Копия с подписками зашифрована":"Копия без ссылок подписок зашифрована");
            }else{
                ProtectedCopy v=ProtectedCopy.load(file,secret);
                // All validation has finished. Opening a snapshot never contacts a provider.
                refreshHours=0;nextRefresh=0;
                source.setText(tablet==null?"":v.address);
                favorites.clear();favorites.addAll(v.stars);
                feeds.clear();feeds.putAll(v.feeds);
                policy.setText(v.rules);resolver=v.resolver;access.setSelected(v.access);
                acceptReviewed(v.active);imported=v.address;
                for(int i=0;i<items.size();i++)if(items.get(i).id.equals(v.selected))servers.setSelectedIndex(i);
                if(tablet!=null){tablet.cancelProbe();tablet.ping.clear();tablet.filter="";tablet.onlyFavorites=false;tablet.rebuild();}
                message("Копия открыта. Групп подписок · "+feeds.size());
            }
        }catch(Exception ex){message("Проверь пароль, путь и формат копии");}
        finally{
            password.setText("");repeat.setText("");
            if(secret!=null)Arrays.fill(secret,'\0');
            if(confirm!=null)Arrays.fill(confirm,'\0');
        }
    }
    // Opt-in session snapshots. A group never contains profiles without transport protection.
    static final class Feed {
        final String url;
        final Profile.Batch batch=new Profile.Batch();
        Feed(String link,java.util.List<Profile> profiles,String usage){
            url=link;batch.usage=usage;
            for(Profile p:profiles)if(!p.blocked&&!p.plain)batch.items.putIfAbsent(p.id,p);
        }
        public String toString(){return java.net.URI.create(url).getHost()+"  ·  "+batch.items.size();}
    }
    final LinkedHashMap<String,Feed> feeds=new LinkedHashMap<>();
    String imported="",currentUsage="";
    void remember(){
        if(working||refreshing||!load.isEnabled())return;
        try{
            Profile.subscription(imported);
            if(!source.getText().trim().equals(imported)||items.isEmpty())throw new IOException();
            Feed f=new Feed(imported,items,currentUsage);
            if(f.batch.items.isEmpty())throw new IOException();
            if(feeds.size()>=16&&!feeds.containsKey(imported)){message("Лимит · 16 подписок");return;}
            feeds.put(imported,f);message("Защищённые профили сохранены до выхода");
        }catch(Exception e){message("Сначала загрузи HTTPS-подписку с защищёнными профилями");}
    }
    void switchFeed(Feed f){
        if(working||refreshing||!load.isEnabled()||!feeds.containsKey(f.url))return;
        try{
            source.setText(f.url);refreshHours=0;acceptReviewed(f.batch);imported=f.url;
            if(tablet!=null){tablet.cancelProbe();tablet.filter="";tablet.onlyFavorites=false;tablet.go(1);tablet.rebuild();}
        }catch(Exception ex){message("Не удалось открыть группу");}
    }
    void library(){
        if(working||refreshing||!load.isEnabled())return;
        JComboBox<String> choices=new JComboBox<>();ArrayList<Feed> list=new ArrayList<>(feeds.values());
        for(int i=0;i<list.size();i++)choices.addItem((i+1)+" · "+list.get(i));
        int action=JOptionPane.showOptionDialog(this,new Object[]{"До выхода хранятся ссылка и защищённые профили.",
            "Смена группы заменяет список и сбрасывает резерв, приложения и расписание.",choices},
            "Подписки",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,
            new String[]{"Запомнить текущую","Открыть","Забыть","Отмена"},"Отмена");
        if(action==0)remember();
        else if(choices.getSelectedIndex()>=0){
            Feed f=list.get(choices.getSelectedIndex());
            if(action==1)switchFeed(f);else if(action==2)feeds.remove(f.url);
        }
    }
    void toolsMenu(){
        if(working||refreshing||!load.isEnabled())return;
        String[] actions={"Проверить маршрут","Готовые правила","Доменные зоны","Подписки"};
        Object action=JOptionPane.showInputDialog(this,"Выбери действие","Vela",JOptionPane.PLAIN_MESSAGE,null,actions,actions[0]);
        if(action==null)return;
        try{
            if(action.equals(actions[0])){
                String query=JOptionPane.showInputDialog(this,Routes.SCOPE+"\nexample.org, 192.168.1.1, udp:443");
                if(query!=null)message(new Routes(policy.getText()).preview(query));
            }else if(action.equals(actions[1])){
                Object pack=JOptionPane.showInputDialog(this,"Добавить в конец списка. Прямой маршрут открывает твой IP.","Vela",JOptionPane.WARNING_MESSAGE,null,Routes.PACKS,Routes.PACKS[0]);
                if(pack!=null)policy.setText(Routes.appendPack(policy.getText(),Arrays.asList(Routes.PACKS).indexOf(pack)));
            }else if(action.equals(actions[2]))zones();else library();
        }catch(Profile.Problem bad){message(bad.getMessage());}
    }
    void settings(){
        JComboBox<String> dns=new JComboBox<>(new String[]{Options.DOH,Options.ADS,"tls://1.1.1.1","https://dns.quad9.net/dns-query"});
        dns.setEditable(true);dns.setSelectedItem(resolver);
        JTextField name=new JTextField(appName.equals("@manual")?"":appName,18);
        JComboBox<String> apps=new JComboBox<>(),alternate=new JComboBox<>();
        apps.addItem("Основной сервер");alternate.addItem("Выкл.");
        ArrayList<String> links=new ArrayList<>();links.add("");
        for(Profile p:items)if(!p.plain&&!p.blocked){
            links.add(p.link);String label=(favorites.contains(p.id)?"★ ":"")+p.label;
            apps.addItem(label);alternate.addItem(label);
        }
        apps.setSelectedIndex(Math.max(0,links.indexOf(target)));
        alternate.setSelectedIndex(Math.max(0,links.indexOf(backup)));
        JComboBox<Integer> hours=new JComboBox<>(new Integer[]{0,1,6,12,24});hours.setSelectedItem(refreshHours);
        JCheckBox lock=new JCheckBox("Linux · Защита при остановке приложения",strict);
        ArrayList<Object> args=new ArrayList<>(Arrays.asList("DNS · DoH / DoT",dns,"Приложение · имя процесса, например firefox.exe",name,
            "Сервер приложения после правил маршрутов",apps,english?"No process name = manual SOCKS5. Unidentified flows use the primary server.":"Пустое имя = SOCKS5 вручную. Неопознанные потоки пойдут на основной сервер.","Резервный сервер",alternate,
            "При выборе резерва проверяем TLS на connectivitycheck.gstatic.com каждые 30 с.",
            "Обновление подписки в часах · 0 отключает",hours,"Только когда окно открыто и VPN отключён."));
        if(windowsSpeed!=null){
            JButton chartSettings=new JButton(tr("График скорости"));
            chartSettings.addActionListener(e->windowsSpeed.settings());args.add(chartSettings);
        }
        if(!Session.WINDOWS){args.add(lock);args.add("Блокирует прямые маршруты. После сбоя запусти sudo ./unlock-linux");}
        for(int i=0;i<args.size();i++)if(args.get(i) instanceof String)args.set(i,tr((String)args.get(i)));
        if(JOptionPane.showConfirmDialog(this,args.toArray(),"Vela",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        try{
            String value=dns.getEditor().getItem().toString().trim();Options.dns(value);
            String key=name.getText().trim();
            if(key.isEmpty())key="@manual";else if(apps.getSelectedIndex()!=0&&!key.matches("[a-zA-Z0-9._+ -]{1,100}"))throw new IOException();
            resolver=value;appName=apps.getSelectedIndex()==0?"":key;
            target=links.get(apps.getSelectedIndex());backup=links.get(alternate.getSelectedIndex());
            refreshHours=(int)hours.getSelectedItem();nextRefresh=System.currentTimeMillis()+3600000L*refreshHours;strict=lock.isSelected();
        }catch(Exception bad){message("Проверь DNS и имя процесса");}
    }
    boolean refreshProfiles(Profile.Batch batch,String previous)throws Exception{
        if(batch.plainCount()!=0||batch.skipped>0||batch.items.isEmpty())return false;
        String oldApp=appName,oldTarget=target,oldBackup=backup;
        Set<String> links=new HashSet<>();boolean present=previous.isEmpty();
        for(Profile profile:batch.items.values()){
            if(profile.blocked)return false;
            links.add(profile.link);if(profile.id.equals(previous))present=true;
        }
        if(!present||(!target.isEmpty()&&!links.contains(target))||(!backup.isEmpty()&&!links.contains(backup))){
            journal.add(Options.Event.SKIP);return false;
        }
        if(!review(batch))return false;
        appName=oldApp;target=oldTarget;backup=oldBackup;
        servers.setSelectedIndex(-1);
        for(int i=0;i<items.size();i++)if(items.get(i).id.equals(previous))servers.setSelectedIndex(i);
        return true;
    }
    void scheduled(){
        if(tablet!=null&&(tablet.loading||tablet.sheet!=null||tablet.probeBusy))return;
        if(copyOpen||working||refreshing||refreshHours==0||System.currentTimeMillis()<nextRefresh||!load.isEnabled())return;
        String link=source.getText().trim();if(!link.equals(imported)||!link.startsWith("https://")||link.contains("\n"))return;
        nextRefresh=System.currentTimeMillis()+3600000L*refreshHours;refreshing=true;
        new SwingWorker<Profile.Batch,Void>(){
            protected Profile.Batch doInBackground()throws Exception{return Profile.fetch(link,null);}
            protected void done(){
                refreshing=false;
                try{
                    Profile.Batch batch=get();
                    if((tablet!=null&&(tablet.sheet!=null||tablet.probeBusy))||working||!source.getText().trim().equals(link)||batch.plainCount()!=0||batch.skipped>0)return;
                    String previous=servers.getSelectedIndex()<0?"":items.get(servers.getSelectedIndex()).id;
                    if(!refreshProfiles(batch,previous))return;
                    imported=link;
                    if(feeds.containsKey(link))feeds.put(link,new Feed(link,items,batch.usage));
                    journal.add(Options.Event.REFRESH);
                }catch(Exception ex){journal.add(Options.Event.SKIP);}
            }
        }.execute();
    }
    void runSpeed(){
        Benchmark test=benchmark;
        if(test==null){message("Сначала подключи VPN");return;}
        if(JOptionPane.showConfirmDialog(this,"Cloudflare · 5 MiB · VPN","Vela",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        speed.setEnabled(false);
        new SwingWorker<String,Void>(){
            protected String doInBackground()throws Exception{return test.measure();}
            protected void done(){
                speed.setEnabled(true);
                if(test!=benchmark)return;
                try{message(get());}catch(Exception e){message("Тест скорости недоступен");}
            }
        }.execute();
    }
    void toggleStar(){
        int index=servers.getSelectedIndex();if(index<0)return;
        Profile p=items.get(index);
        if(!favorites.add(p.id))favorites.remove(p.id);
        servers.removeItemAt(index);servers.insertItemAt(caption(p),index);servers.setSelectedIndex(index);
    }
    String caption(Profile p){return (favorites.contains(p.id)?"★  ":"")+p.protocol+(p.plain?" · БЕЗ ЗАЩИТЫ":"")+"   ·   "+p.label;}
    void zones(){
        Object zone=JOptionPane.showInputDialog(this,"Сайты в этих зонах будут открываться напрямую.","Vela",JOptionPane.WARNING_MESSAGE,null,Options.COUNTRIES,Options.COUNTRIES[0]);
        if(zone!=null)policy.setText((policy.getText()+"\n"+Options.preset(Arrays.asList(Options.COUNTRIES).indexOf(zone))).trim());
    }


    static JLabel label(String s,int size,Color c){
        JLabel l=new JLabel(s);l.setForeground(c);
        l.setFont(new Font("Dialog",size>=18?Font.BOLD:Font.PLAIN,size));
        return l;
    }
    static JTextArea area(int lines){
        JTextArea t=new JTextArea(lines,24);
        t.setLineWrap(true);t.setFont(new Font("Monospaced",Font.PLAIN,14));t.setBorder(new EmptyBorder(10,12,10,12));
        t.setForeground(TEXT);t.setBackground(CARD);t.setCaretColor(BLUE);t.setSelectionColor(BLUE);return t;
    }
    static JButton button(String name,boolean primary){
        JButton b=new JButton(name);b.setBackground(primary?BLUE:CARD);b.setForeground(primary?BG:TEXT);
        b.setFont(new Font("Dialog",Font.BOLD,14));b.setBorder(new EmptyBorder(13,20,13,20));b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));return b;
    }
    static JPanel panel(int gap){JPanel p=new JPanel(new BorderLayout(gap,gap));p.setBackground(BG);return p;}
    static JPanel stack(Component... parts){
        JPanel p=panel(0);p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));
        for(Component part:parts){
            ((JComponent)part).setAlignmentX(LEFT_ALIGNMENT);
            p.add(part);p.add(Box.createVerticalStrut(12));
        }
        return p;
    }
    static JScrollPane scroll(JTextArea t){
        JScrollPane s=new JScrollPane(t);s.setBorder(null);return s;
    }
    Tablet tablet;
    WindowsSpeed windowsSpeed;
    Desktop(){
        super("Vela 3.10 · Desktop");
        english=store.getBoolean("english",false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        if(!Session.WINDOWS||!Boolean.getBoolean("vela.classic")){
            setTitle("Vela 3.10 · "+(Session.WINDOWS?"Windows":"Linux"));
            if(Session.WINDOWS)windowsSpeed=new WindowsSpeed(this);
            policy.setText(store.get("routes",""));
            access.setSelected(store.getBoolean("access",false));
            access.addActionListener(e->{store.putBoolean("access",access.isSelected());if(access.isSelected())suggest();});
            new javax.swing.Timer(60000,e->scheduled()).start();
            tablet=new Tablet(this);setContentPane(tablet);setMinimumSize(new Dimension(420,540));
            Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            setSize(Math.min(1180,screen.width-36),Math.min(800,screen.height-64));setLocationRelativeTo(null);
        }else{
        JPanel root=panel(22);root.setBorder(new EmptyBorder(26,30,26,30));
        JPanel header=panel(12);header.add(label("Vela",32,BLUE),BorderLayout.WEST);
        header.add(label("  /  3.10    DESKTOP",13,MUTE),BorderLayout.CENTER);
        header.add(status,BorderLayout.EAST);root.add(header,BorderLayout.NORTH);
        JPanel columns=new JPanel(new GridLayout(1,2,28,0));columns.setOpaque(false);
        servers.setMaximumSize(new Dimension(Integer.MAX_VALUE,40));
        servers.setPreferredSize(new Dimension(275,40));servers.setBackground(CARD);servers.setForeground(TEXT);
        source.setToolTipText("Вставь одну ссылку или несколько, по одной на строку");
        policy.setText(store.get("routes",""));
        JPanel editButtons=panel(8);editButtons.add(addRule,BorderLayout.WEST);editButtons.add(save,BorderLayout.CENTER);
        editButtons.setMaximumSize(new Dimension(Integer.MAX_VALUE,48));
        access.setBackground(BG);access.setForeground(BLUE);
        access.setSelected(store.getBoolean("access",false));
        access.addActionListener(e->{store.putBoolean("access",access.isSelected());if(access.isSelected())suggest();});
        addRule.addActionListener(e->addRule());
        columns.add(stack(label("Серверы",21,TEXT),label("Подписка, ссылка, YAML, JSON, WireGuard или OpenVPN",13,MUTE),
            scroll(source),actions(load,file,favorite),servers,quota,
            access,label("Защищённый DNS, без UDP 443 для приложений.",13,MUTE),
            actions(archive,restore,options)));
        columns.add(stack(label("Правила маршрутов",21,TEXT),label("По порядку сверху вниз. Остальное через VPN.",13,MUTE),
            scroll(policy),editButtons,label("vpn api.example.org     •     direct example.org",13,BLUE),
            label("block 203.0.113.0/24     •     block udp:443",13,BLUE),
            label("direct открывает сайт с твоего IP.",13,WARN),actions(presets,speed,logButton(),appPanel())));
        root.add(columns,BorderLayout.CENTER);
        file.addActionListener(e->pick());archive.addActionListener(e->saveCopy(true));restore.addActionListener(e->saveCopy(false));
        options.addActionListener(e->settings());presets.addActionListener(e->toolsMenu());speed.addActionListener(e->runSpeed());favorite.addActionListener(e->toggleStar());
        new javax.swing.Timer(60000,e->scheduled()).start();
        JPanel foot=panel(15);foot.add(stack(label("Kill switch   ·   Автоматически",15,BLUE),
            label("При сбое рабочего ядра туннель остаётся до перезапуска.",13,MUTE)),BorderLayout.CENTER);
        windowsSpeed=new WindowsSpeed(this);foot.add(windowsSpeed,BorderLayout.WEST);
        foot.add(connect,BorderLayout.EAST);root.add(foot,BorderLayout.SOUTH);
        JButton language=button(english?"RU":"EN",false);
        JButton graphButton=button("График скорости",false);
        graphButton.addActionListener(e->windowsSpeed.settings());
        JPanel side=panel(14);side.add(graphButton,BorderLayout.WEST);side.add(status,BorderLayout.CENTER);side.add(language,BorderLayout.EAST);header.add(side,BorderLayout.EAST);
        language.addActionListener(e->{
            english=!english;store.putBoolean("english",english);
            message(english?"Restart Vela to apply English. Some detailed messages remain in Russian.":"Перезапусти Vela для смены языка.");
        });
        if(english)translate(root);
        setContentPane(root);setMinimumSize(new Dimension(900,680));setSize(1000,712);setLocationRelativeTo(null);
        load.addActionListener(e->read());
        source.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void changedUpdate(javax.swing.event.DocumentEvent e){items.clear();servers.removeAllItems();appName=backup=target="";refreshHours=0;quota.setText("—");}
            public void insertUpdate(javax.swing.event.DocumentEvent e){changedUpdate(e);}
            public void removeUpdate(javax.swing.event.DocumentEvent e){changedUpdate(e);}
        });
        }
        save.addActionListener(e->{
            try{
                new Routes(policy.getText());store.put("routes",policy.getText());store.flush();
                message("Правила сохранены в локальных настройках пользователя.");
            }catch(Profile.Problem bad){message(bad.getMessage());}catch(Exception bad){message("Не удалось сохранить правила");}
        });
        connect.addActionListener(e->{if(working)stop();else startSession();});
        addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){
            if(working){message("Сначала отключи туннель в Vela.");return;}
            if(tablet!=null)tablet.cancelProbe();
            dispose();System.exit(0);
        }});
    }
    JButton logButton(){
        JButton b=button("Журнал",false);b.addActionListener(e->{JTextArea log=area(12);log.setText(journal.dump());log.setEditable(false);JOptionPane.showMessageDialog(this,scroll(log),"Vela",JOptionPane.PLAIN_MESSAGE);});return b;
    }
    void message(String msg){
        if(tablet!=null){
            if(msg.length()>50){Tablet.Sheet s=tablet.show("Vela");s.note(msg);s.submit("OK",()->{});}
            else tablet.message(msg);
            return;
        }
        JOptionPane.showMessageDialog(this,tr(msg),"Vela",JOptionPane.INFORMATION_MESSAGE);}
    void addRule(){
        JTextField value=new JTextField(27);
        JComboBox<String> pick=new JComboBox<>(Routes.CAPTIONS);
        Object[] form={"Сайт, IP, сеть или порт",value,"Действие",pick,
            "Напрямую — сайт увидит твой IP.","Новое правило будет первым."};
        while(JOptionPane.showConfirmDialog(this,form,"Новое правило",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION){
            try{
                String rule=Routes.make(pick.getSelectedIndex(),value.getText());
                policy.setText(Routes.change(policy.getText(),-1,rule,true));
                policy.setCaretPosition(0);return;
            }catch(Profile.Problem bad){message(bad.getMessage());}
        }
    }
    void suggest(){
        for(int i=0;i<items.size();i++)if(items.get(i).suitableForAccess()){
            servers.setSelectedIndex(i);return;
        }
    }
    boolean read(){
        String raw=source.getText().trim();
        if(raw.startsWith("https://")&&!raw.contains("\n")){
            final String host;
            try{host=Profile.subscription(raw).getAuthority();}
            catch(Exception e){message("Проверь адрес подписки");return false;}
            if(JOptionPane.showConfirmDialog(this,"Загрузить список серверов с "+host+"?",
                    "Подписка",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return false;
            load.setEnabled(false);connect.setEnabled(false);source.setEditable(false);
            showState("Загрузка подписки…",BLUE);
            new SwingWorker<Profile.Batch,Void>(){
                protected Profile.Batch doInBackground()throws Exception{return Profile.fetch(raw,null);}
                protected void done(){
                    load.setEnabled(true);connect.setEnabled(true);source.setEditable(true);showState("Отключено",MUTE);
                    try{if(review(get()))imported=raw;}catch(Exception e){
                        message(e.getCause() instanceof Profile.DeviceRequired?"Подписка требует HWID. На ПК он не отправляется.":"Не удалось загрузить подписку. Проверь доступность и HTTPS-ссылку.");
                    }
                }
            }.execute();
            return false;
        }
        try{return review(Profile.review(raw));}
        catch(Exception e){message("Проверь ссылки. Вставь профили по одному на строку.");return false;}
    }
    boolean review(Profile.Batch batch)throws Exception{
        int plain=batch.plainCount();
        if(plain>0){
            String[] options={plain==batch.items.size()?"Отмена":"Только защищённые","Добавить без защиты","Отмена"};
            if(english)for(int i=0;i<options.length;i++)options[i]=tr(options[i]);
            int choice=JOptionPane.showOptionDialog(this,
                english?"Unencrypted VLESS · "+plain+"\nKeys and plaintext traffic can be intercepted. Applies only to this import.":"VLESS без защиты · "+plain+"\nКлюч и незашифрованные данные могут быть перехвачены.\nРазрешение действует только на этот импорт.",
                "Предупреждение",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,options,options[0]);
            if(choice==0&&plain<batch.items.size())batch=batch.protectedOnly();
            else if(choice!=1)return false;
        }
        return acceptReviewed(batch);
    }
    boolean acceptReviewed(Profile.Batch batch)throws Exception{
        if(batch.items.isEmpty())return false;
        imported="";currentUsage=batch.usage;
        items.clear();servers.removeAllItems();appName=backup=target="";
        String usage=Options.usage(batch.usage);quota.setText(usage.isEmpty()?tr("Профили · "+batch.items.size()):tr("Остаток и срок")+" · "+usage);
        journal.add(Options.Event.IMPORT);
        int safe=-1;
        Set<String> unique=new HashSet<>();
        for(Profile p:batch.items.values()){
            if(!unique.add(p.id))continue;
            if(!p.plain&&safe<0)safe=items.size();
            items.add(p);servers.addItem(caption(p));
        }
        if(usage.isEmpty())quota.setText(tr("Профили · "+items.size()));
        servers.setSelectedIndex(safe);
        if(access.isSelected())suggest();
        if(safe<0)message("Выбери сервер без защиты вручную в списке.");
        if(!batch.missing.isEmpty())message("Пропущено записей: "+batch.missing.size());
        return !items.isEmpty();
    }
    void locked(boolean b){
        for(JButton button:new JButton[]{file,archive,restore,options,presets,favorite})button.setEnabled(!b);
        working=b;access.setEnabled(!b);addRule.setEnabled(!b);
        source.setEditable(!b);policy.setEditable(!b);load.setEnabled(!b);servers.setEnabled(!b);
        connect.setText(tr(b?"Отключить":"Подключить"));connect.setEnabled(true);
    }
    void showState(String text,Color color){status.setText(tr(text));status.setForeground(color);if(tablet!=null)tablet.updateState();if(windowsSpeed!=null)windowsSpeed.sync();}
    void stop(){
        stopping=true;connect.setEnabled(false);showState("Завершение…",MUTE);
        Process p=helper;
        if(p!=null)try{p.getOutputStream().write("STOP\n".getBytes(StandardCharsets.UTF_8));p.getOutputStream().close();}catch(IOException ignored){}
    }
    void startSession(){
        if(items.isEmpty()&&!read())return;
        if(strict&&!Session.WINDOWS&&new File("/usr/sbin/iptables-nft").canExecute()==false){message("Linux · iptables-nft");return;}
        if(servers.getSelectedIndex()<0)return;
        String rules=policy.getText();
        try{new Routes(rules);}catch(Profile.Problem bad){message(bad.getMessage());return;}
        Profile selected=items.get(servers.getSelectedIndex());
        boolean mode=access.isSelected();
        if(selected.plain&&JOptionPane.showConfirmDialog(this,
            english?"VLESS is unencrypted. Connect anyway?":"Канал VLESS не зашифрован. Подключиться без защиты?",
            "Vela",JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.OK_OPTION)return;
        String link=selected.link;
        if(!backup.isEmpty()&&(selected.plain||backup.equals(link))){message("Выбери другой защищённый резервный сервер");return;}
        if(strict&&JOptionPane.showConfirmDialog(this,english?"Direct access will be blocked until disconnect. Recover after a crash with sudo ./unlock-linux":"Прямой доступ будет заблокирован до отключения VPN. После сбоя запусти sudo ./unlock-linux","Linux",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        journal.add(Options.Event.START);
        locked(true);stopping=false;showState("Создание туннеля…",BLUE);
        new Thread(()->{
            try{
                ArrayList<String> cmd=new ArrayList<>();
                if(!Session.WINDOWS){
                    if(new File("/usr/bin/pkexec").canExecute())cmd.add("/usr/bin/pkexec");
                    else cmd.add("/usr/bin/sudo");
                }
                cmd.add(new File("runtime/bin/java"+(Session.WINDOWS?".exe":"")).getCanonicalPath());
                cmd.add("-cp");cmd.add(new File("Vela.jar").getCanonicalPath()+File.pathSeparator+new File("json.jar").getCanonicalPath()+File.pathSeparator+new File("yaml.jar").getCanonicalPath());
                cmd.add(Desktop.class.getName());cmd.add("--session");cmd.add(new File(".").getCanonicalPath());
                Process p=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                helper=p;
                if(stopping){p.getOutputStream().close();return;}
                p.getOutputStream().write((Profile.obj("link",link,"rules",rules,"access",mode,"plainConsent",selected.plain,"dns",resolver,"strict",strict,"speed",true,"backup",backup,"app",appName,"manual",!appName.isEmpty(),"target",target)+"\n").getBytes(StandardCharsets.UTF_8));
                p.getOutputStream().flush();
                BufferedReader lines=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8));
                for(String s;(s=lines.readLine())!=null;){
                    if(s.startsWith("APP ")){String[] values=s.split(" ");manual=new Benchmark(Integer.parseInt(values[1]),values[2]);continue;}
                    if(s.startsWith("TEST ")){String[] values=s.split(" ");benchmark=new Benchmark(Integer.parseInt(values[1]),values[2]);continue;}
                    if(s.equals("SWITCH")){
                        journal.add(Options.Event.SWITCH);
                        SwingUtilities.invokeLater(()->{
                            String now=items.get(servers.getSelectedIndex()).link.equals(link)?backup:link;
                            for(int i=0;i<items.size();i++)if(items.get(i).link.equals(now)){servers.setSelectedIndex(i);break;}
                        });continue;
                    }
                    boolean ok=s.equals("ACTIVE");
                    if(!ok)benchmark=manual=null;
                    journal.add(ok?Options.Event.CONNECTED:Options.Event.HOLD);
                    SwingUtilities.invokeLater(()->{
                        if(!stopping)showState(ok?(selected.plain?"VLESS без защиты":"Туннель активен  ·  Доступ не проверен"):"Трафик VPN остановлен  ·  Перезапуск…",ok&&!selected.plain?BLUE:WARN);
                    });
                }
            }catch(Exception ignored){}
            finally{
                if(helper!=null)try{helper.getOutputStream().close();helper.waitFor();}catch(Exception ignored){}
                helper=null;benchmark=manual=null;journal.add(stopping?Options.Event.STOP:Options.Event.ERROR);
                SwingUtilities.invokeLater(()->{
                    locked(false);showState(stopping?"Отключено":"Нет защиты  ·  Туннель остановлен",stopping?MUTE:WARN);
                    if(!stopping)message(strict?"Проверь iptables-nft. Для восстановления сети запусти sudo ./unlock-linux":"Проверь права администратора, доступность сети и TUN. Трафик может идти напрямую.");
                });
            }
        },"vela-session").start();
    }
    public static void main(String[] args){
        System.setProperty("awt.useSystemAAFontSettings","on");
        if(args.length==2&&args[0].equals("--session")){
            try{Session.folder=new File(args[1]);Session.serve();}catch(Exception failure){System.exit(1);}
        }else SwingUtilities.invokeLater(()->new Desktop().setVisible(true));
    }
}
