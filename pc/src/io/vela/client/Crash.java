package io.vela.client;

/** The report stays on the computer. It names classes and code lines, never addresses or keys. */
final class Crash {
    static void watch(App app){
        Thread.setDefaultUncaughtExceptionHandler((t,e)->{
            String s=report("5.0.1",System.getProperty("os.name")+" "+System.getProperty("os.version")+" · Java "+Runtime.version().feature(),e);
            System.err.println(s);
            try{java.nio.file.Files.writeString(new java.io.File(android.content.Context.home,"crash.txt").toPath(),s);}catch(java.io.IOException ignored){}
            if(e instanceof OutOfMemoryError||e instanceof LinkageError)Runtime.getRuntime().halt(10);
            app.ui.post(()->app.message("В Vela произошла ошибка. Отчёт сохранён в папке данных"));
        });
    }
    static String report(String version,String device,Throwable error){
        StringBuilder s=new StringBuilder("Vela ").append(version).append('\n').append(device).append('\n');
        Throwable t=error;
        for(int depth=0;t!=null&&depth<4;depth++,t=t.getCause()==t?null:t.getCause()){
            s.append(depth==0?"\n":"\nCaused by ").append(t.getClass().getName());
            StackTraceElement[] lines=t.getStackTrace();for(int i=0;i<Math.min(depth==0?30:14,lines.length);i++)s.append("\n  ").append(lines[i]);
        }
        return s.toString();
    }
}
