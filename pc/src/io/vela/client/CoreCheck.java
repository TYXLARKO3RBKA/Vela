package io.vela.client;

import java.nio.file.Path;

/** Used by the build: the same check of the cores that the program makes before every start. */
public final class CoreCheck {
    public static void main(String[] a)throws Exception{CoreUpdate.verify(Path.of(a[0]),a[1].equals("windows"));System.out.println("cores "+a[1]+" ok");}
}
