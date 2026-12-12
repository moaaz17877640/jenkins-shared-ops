import groovy.io.FileType
import org.codehaus.groovy.ast.builder.AstBuilder
import org.codehaus.groovy.control.CompilePhase

def sources = []
['Jenkinsfiles', 'vars', 'src'].each { path ->
    def directory = new File(path)
    if (directory.exists()) {
        directory.eachFileRecurse(FileType.FILES) { file ->
            if (file.name.endsWith('.groovy')) {
                sources << file
            }
        }
    }
}

def standaloneJenkinsfile = new File('testing.jenkinsfile')
if (standaloneJenkinsfile.exists()) {
    sources << standaloneJenkinsfile
}

def failed = false
sources.sort { it.path }.each { file ->
    try {
        new AstBuilder().buildFromString(
            CompilePhase.CONVERSION,
            false,
            file.getText('UTF-8')
        )
        println "Valid Groovy syntax: ${file.path}"
    } catch (Exception error) {
        System.err.println "Invalid Groovy syntax: ${file.path}"
        System.err.println error.message
        failed = true
    }
}

if (failed) {
    System.exit(1)
}
