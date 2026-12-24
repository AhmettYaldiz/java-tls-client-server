from cryptography import x509
from cryptography.x509.oid import NameOID, ExtendedKeyUsageOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.hazmat.primitives.serialization import pkcs12
from datetime import datetime, timezone, timedelta
from pathlib import Path
import ipaddress
import os
import subprocess
p=Path(__file__).resolve().parents[2]/'cert'
if p.exists(): raise SystemExit('cert/ already exists; will not overwrite it.')
password=os.environ.get("PPC_TLS_PASSWORD", "").encode()
if len(password) < 6: raise SystemExit("Set PPC_TLS_PASSWORD to a local test password of at least six characters.")
p.mkdir()
def name(cn): return x509.Name([x509.NameAttribute(NameOID.COUNTRY_NAME,'ES'),x509.NameAttribute(NameOID.ORGANIZATION_NAME,'Local TLS Demo'),x509.NameAttribute(NameOID.ORGANIZATIONAL_UNIT_NAME,'Development'),x509.NameAttribute(NameOID.COMMON_NAME,cn)])
def key(): return rsa.generate_private_key(public_exponent=65537,key_size=2048)
def builder(subject,issuer,k):
 return x509.CertificateBuilder().subject_name(subject).issuer_name(issuer).public_key(k.public_key()).serial_number(x509.random_serial_number()).not_valid_before(datetime.now(timezone.utc)-timedelta(minutes=5)).not_valid_after(datetime.now(timezone.utc)+timedelta(days=365))
ca_key=key(); ca_name=name('Local TLS Demo CA')
ca=builder(ca_name,ca_name,ca_key).add_extension(x509.BasicConstraints(ca=True,path_length=0),True).add_extension(x509.KeyUsage(False,False,False,False,False,True,True,False,False),True).add_extension(x509.SubjectKeyIdentifier.from_public_key(ca_key.public_key()),False).sign(ca_key,hashes.SHA256())
(p/'ca.crt').write_bytes(ca.public_bytes(serialization.Encoding.PEM))
(p/'ca.key.pem').write_bytes(ca_key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.BestAvailableEncryption(password)))
for identity,cn,purpose in [('server','localhost',ExtendedKeyUsageOID.SERVER_AUTH),('client','Local Demo Client',ExtendedKeyUsageOID.CLIENT_AUTH)]:
 k=key(); b=builder(name(cn),ca_name,k).add_extension(x509.BasicConstraints(ca=False,path_length=None),True).add_extension(x509.KeyUsage(True,False,True,False,False,False,False,False,False),True).add_extension(x509.ExtendedKeyUsage([purpose]),False).add_extension(x509.AuthorityKeyIdentifier.from_issuer_public_key(ca_key.public_key()),False)
 if identity=='server': b=b.add_extension(x509.SubjectAlternativeName([x509.DNSName('localhost'),x509.IPAddress(ipaddress.ip_address('127.0.0.1'))]),False)
 cert=b.sign(ca_key,hashes.SHA256())
 (p/(identity+'.crt')).write_bytes(cert.public_bytes(serialization.Encoding.PEM))
 (p/(identity+'.key.pem')).write_bytes(k.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.BestAvailableEncryption(password)))
 (p/(identity+'.p12')).write_bytes(pkcs12.serialize_key_and_certificates(identity.encode(),k,cert,[ca],serialization.BestAvailableEncryption(password)))
 print(identity,cert.subject.rfc4514_string())

subprocess.run(['keytool','-importcert','-noprompt','-alias','ca','-file',str(p/'ca.crt'),'-keystore',str(p/'trust.p12'),'-storetype','PKCS12','-storepass:env','PPC_TLS_PASSWORD'],check=True)
print('Local test certificates generated in', p)
